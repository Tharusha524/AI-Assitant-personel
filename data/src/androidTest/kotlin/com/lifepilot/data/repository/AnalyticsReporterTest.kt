package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.analytics.AnalyticsReporter
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.MoneyEntryDraft
import com.lifepilot.domain.model.HabitDraft
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The reporter over the real database: the same numbers the Insights screen shows. */
@RunWith(AndroidJUnit4::class)
class AnalyticsReporterTest {
    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 31) // Thursday
    private val clock = object : TimeSource {
        override fun now(): Instant = today.atTime(18, 0).atZone(zone).toInstant()
        override fun zone(): ZoneId = zone
    }
    private val prefs = object : UserPreferencesRepository {
        val state = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = state
        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            state.value = transform(state.value)
        }
    }
    private lateinit var db: LifePilotDatabase
    private lateinit var tasks: DefaultTaskRepository
    private lateinit var habits: DefaultHabitRepository
    private lateinit var money: DefaultMoneyRepository
    private lateinit var lifestyle: DefaultLifestyleRepository
    private lateinit var reporter: AnalyticsReporter

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java).build()
        tasks = DefaultTaskRepository(db.taskDao(), db.categoryDao(), clock)
        habits = DefaultHabitRepository(db.habitDao(), clock)
        money = DefaultMoneyRepository(db.moneyDao(), clock)
        lifestyle = DefaultLifestyleRepository(db.lifestyleDao(), clock)
        reporter = AnalyticsReporter(tasks, habits, DefaultFocusRepository(db.focusDao(), clock), money, lifestyle, prefs)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun weekReportReadsEveryPartOfTheApp() = runTest {
        val now = clock.zonedNow()
        assertTrue(reporter.report(ReportPeriod.WEEK, 0, now).isEmpty)

        tasks.complete(tasks.create(TaskDraft(title = "Gym", dueDate = today)))
        tasks.create(TaskDraft(title = "Late one", dueDate = today.minusDays(1)))
        val habit = habits.create(HabitDraft(title = "Read"))
        habits.setDone(habit, today, true)
        lifestyle.addWater(2000, today)
        money.addEntry(MoneyEntryDraft(EntryType.EXPENSE, 1500, null, "", today))

        val report = reporter.report(ReportPeriod.WEEK, 0, now)
        assertEquals(1, report.tasks.completed)
        assertEquals(1, report.tasks.onTime)
        assertEquals(1, report.tasks.overdue)
        assertEquals(100, report.habits.percent)
        assertEquals(1, report.health.waterGoalDays)
        // No currency chosen yet: money is left out.
        assertNull(report.money)

        prefs.update { it.copy(currencyCode = "LKR") }
        assertEquals(1500L, reporter.report(ReportPeriod.WEEK, 0, now).money?.spent)

        // Last week has none of it.
        assertTrue(reporter.report(ReportPeriod.WEEK, -1, now).isEmpty)
    }
}
