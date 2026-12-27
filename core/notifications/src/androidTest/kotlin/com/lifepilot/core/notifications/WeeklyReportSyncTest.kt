package com.lifepilot.core.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.FixedTimeSource
import com.lifepilot.domain.analytics.DateRange
import com.lifepilot.domain.analytics.PeriodReport
import com.lifepilot.domain.analytics.ReportData
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.analytics.ReportReader
import com.lifepilot.domain.analytics.previous
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/** The weekly summary notification as Android really shows it (in this test app, not LifePilot). */
@RunWith(AndroidJUnit4::class)
class WeeklyReportSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone = ZoneId.of("Asia/Colombo")
    private val sunday = LocalDate.of(2027, 1, 3)
    private val time = FixedTimeSource(sunday.atTime(19, 0).atZone(zone).toInstant(), zone)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = object : UserPreferencesRepository {
        val state = MutableStateFlow(UserPreferences())
        override val preferences: Flow<UserPreferences> = state
        override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
            state.value = transform(state.value)
        }
    }
    private var data = emptyData()

    private val reader = ReportReader { period, offset, now ->
        val range = DateRange.of(period, now.toLocalDate(), DayOfWeek.MONDAY, offset)
        PeriodReport.from(period, range, range.previous(period), now, DayOfWeek.MONDAY, data)
    }

    private fun emptyData(tasks: List<Task> = emptyList(), focus: List<FocusSession> = emptyList()) =
        ReportData(tasks, emptyList(), focus, null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), LifestyleSettings())

    private fun doneTask(id: Long, day: LocalDate) = Task(
        id, "Task $id", "", null, Priority.MEDIUM, TaskStatus.COMPLETED, time.now(), time.now(), null, null, null,
        day.atTime(9, 0).atZone(zone).toInstant(), null, null, 0, emptyList(), emptyList(),
    )

    private fun shown(): Notification? =
        context.getSystemService(NotificationManager::class.java).activeNotifications.firstOrNull { it.tag == "weekly_report" }?.notification

    @After
    fun tearDown() {
        NotificationManagerCompat.from(context).cancelAll()
        runBlocking {
            prefs.update { it.copy(weeklyReport = false) }
            WeeklyReportSync(context, reader, prefs, time, scope).syncNow() // cancels the alarm
        }
        scope.cancel()
    }

    @Test
    fun showsTheWeekAndHidesNumbersOnTheLockScreen() = runBlocking {
        val start = sunday.atTime(8, 0).atZone(zone).toInstant()
        data = emptyData(
            tasks = listOf(doneTask(1, sunday), doneTask(2, sunday.minusDays(2)), doneTask(3, sunday.minusDays(6))),
            focus = listOf(FocusSession(1, FocusKind.FOCUS, null, start, 80, start.plusSeconds(80 * 60), true)),
        )
        val sync = WeeklyReportSync(context, reader, prefs, time, scope)
        sync.start()
        sync.onAlarm()

        val n = shown()!!
        assertEquals("Your week", n.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("3 tasks done · 1 h 20 min focus", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility)
        assertEquals("Your weekly summary is ready", n.publicVersion.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun aWeekWithNothingRecordedOrTurnedOffShowsNothing() = runBlocking {
        val sync = WeeklyReportSync(context, reader, prefs, time, scope)
        sync.start()
        sync.onAlarm()
        assertNull(shown())

        data = emptyData(tasks = listOf(doneTask(1, sunday)))
        prefs.update { it.copy(weeklyReport = false) }
        sync.onAlarm()
        assertNull(shown())
    }
}
