package com.lifepilot.feature.analytics

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.analytics.DateRange
import com.lifepilot.domain.analytics.PeriodReport
import com.lifepilot.domain.analytics.ReportData
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.analytics.previous
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.analytics.MoneyData
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class AnalyticsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Asia/Colombo")
    private val now = ZonedDateTime.of(2026, 12, 31, 18, 0, 0, 0, zone)
    private val monday = LocalDate.of(2026, 12, 28)

    private fun task(id: Long, done: LocalDate) = Task(
        id, "Task $id", "", null, Priority.MEDIUM, TaskStatus.COMPLETED, Instant.EPOCH, Instant.EPOCH, null, null, null,
        done.atTime(10, 0).atZone(zone).toInstant(), null, null, 0, emptyList(), emptyList(),
    )

    private fun report(data: ReportData, offset: Int = 0): PeriodReport {
        val range = DateRange.of(ReportPeriod.WEEK, now.toLocalDate(), DayOfWeek.MONDAY, offset)
        return PeriodReport.from(ReportPeriod.WEEK, range, range.previous(ReportPeriod.WEEK), now, DayOfWeek.MONDAY, data)
    }

    private fun data(tasks: List<Task> = emptyList(), habits: List<Habit> = emptyList(), money: MoneyData? = null) =
        ReportData(tasks, habits, emptyList(), money, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), LifestyleSettings())

    private fun show(state: AnalyticsUiState, actions: AnalyticsActions = AnalyticsActions()) = compose.setContent {
        LifePilotTheme { AnalyticsContent(state, onBack = {}, actions = actions) }
    }

    @Test
    fun emptyWeekSaysSoAndNextIsOffForTheCurrentWeek() {
        show(AnalyticsUiState(report(data()), 0, UserPreferences()))
        compose.onNodeWithTag("analytics_empty").assertExists()
        compose.onNodeWithTag("analytics_period_title").assertTextContains("This week")
        compose.onNodeWithTag("analytics_next").assertIsNotEnabled()
    }

    @Test
    fun weekShowsTasksHabitsAndMoney() {
        val habit = Habit(7, "Read", HabitSchedule(), null, null, monday.minusDays(10).atStartOfDay(zone).toInstant(), false, setOf(monday, monday.plusDays(1)))
        val money = MoneyData(listOf(MoneyEntry(1, EntryType.EXPENSE, 150_000, null, "", monday, Instant.EPOCH)), emptyList())
        show(
            AnalyticsUiState(
                report(data(tasks = listOf(task(1, monday), task(2, now.toLocalDate()), task(3, now.toLocalDate())), habits = listOf(habit), money = money)),
                0,
                UserPreferences(currencyCode = "LKR"),
            ),
        )
        compose.onNodeWithTag("analytics_highlights").assertExists()
        compose.onNodeWithText("Tasks done: 3").assertExists()
        compose.onNodeWithTag("analytics_tasks_total").assertTextContains("3 tasks done")
        compose.onNodeWithTag("analytics_list").performScrollToNode(hasTestTag("analytics_habit_7"))
        // Done Monday and Tuesday, missed Wednesday; Thursday is today and not done yet.
        compose.onNodeWithText("2 of 3 days").assertExists()
        compose.onNodeWithTag("analytics_list").performScrollToNode(hasTestTag("analytics_money_total"))
        compose.onNodeWithTag("analytics_money_total").assertTextContains("1,500", substring = true)
    }

    @Test
    fun periodButtonsAndWeeklySwitchCallBack() {
        var period: ReportPeriod? = null
        var previous = 0
        var weekly: Boolean? = null
        show(
            AnalyticsUiState(report(data(), offset = -1), -1, UserPreferences(weeklyReport = true)),
            AnalyticsActions(onPeriod = { period = it }, onPrevious = { previous++ }, onWeeklyReport = { weekly = it }),
        )
        compose.onNodeWithTag("analytics_period_title").assertTextContains("Last week")
        compose.onNodeWithText("Month").performClick()
        compose.onNodeWithTag("analytics_previous").performClick()
        compose.onNodeWithTag("analytics_list").performScrollToNode(hasTestTag("analytics_weekly_report"))
        compose.onNodeWithTag("analytics_weekly_report").performClick()
        assertEquals(ReportPeriod.MONTH, period)
        assertEquals(1, previous)
        assertEquals(false, weekly)
    }
}
