package com.lifepilot.feature.habits

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.model.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class HabitScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 26) // a Saturday

    private val habit = Habit(
        id = 4, title = "Read 10 pages", schedule = HabitSchedule(), reminderTime = null, colorArgb = null,
        createdAt = Instant.EPOCH, archived = false, checks = setOf(today.minusDays(1)),
    )

    private fun show(onSetDone: (Habit, LocalDate, Boolean) -> Unit) {
        val stats = HabitStats.of(habit, today, today.minusDays(10), DayOfWeek.MONDAY)
        compose.setContent {
            LifePilotTheme {
                HabitsContent(
                    state = HabitsUiState(today, DayOfWeek.MONDAY, listOf(HabitItem(habit, stats)), emptyList()),
                    onBack = {}, onOpenHabit = {}, onAddHabit = {}, onSetDone = onSetDone,
                )
            }
        }
    }

    @Test
    fun cardShowsStreakAndTodayCheckMarksDone() {
        val calls = mutableListOf<Triple<Long, LocalDate, Boolean>>()
        show { h, d, done -> calls += Triple(h.id, d, done) }
        compose.onNodeWithText("Every day · 1-day streak").assertIsDisplayed()
        compose.onNodeWithTag("habit_today_4").performClick()
        assertEquals(listOf(Triple(4L, today, true)), calls)
    }

    @Test
    fun weekStripUndoesYesterday() {
        val calls = mutableListOf<Triple<Long, LocalDate, Boolean>>()
        show { h, d, done -> calls += Triple(h.id, d, done) }
        val yesterday = today.minusDays(1).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        compose.onNodeWithContentDescription(yesterday).performClick()
        assertEquals(listOf(Triple(4L, today.minusDays(1), false)), calls)
    }

    @Test
    fun someDaysShowsDayChipsAndReminderShowsTime() {
        var state by mutableStateOf(HabitEditorUiState(loading = false, draft = HabitEditorDraft(title = "Gym")))
        compose.setContent {
            LifePilotTheme {
                HabitEditorContent(
                    state = state, stats = null, timeFormat = TimeFormat.TWENTY_FOUR_HOUR,
                    onEdit = { change -> state = state.copy(draft = change(state.draft)) },
                    onSave = {}, onClose = {}, onSetArchived = {}, onDelete = {},
                )
            }
        }
        compose.onNodeWithText("Some days").performClick()
        assertEquals(HabitFrequency.WEEKDAYS, state.draft.frequency)
        val monday = DayOfWeek.MONDAY.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        compose.onNodeWithText(monday).performClick()
        assertEquals(listOf(1), state.draft.days)

        compose.onNodeWithTag("habit_reminder_switch").performClick()
        compose.onNodeWithText("20:00").assertIsDisplayed()
    }
}
