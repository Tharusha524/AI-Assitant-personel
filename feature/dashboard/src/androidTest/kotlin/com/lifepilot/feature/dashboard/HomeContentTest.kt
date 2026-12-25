package com.lifepilot.feature.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.DailySummary
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.HomeSection
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class HomeContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 26)

    private fun task(id: Long, title: String, due: LocalDate) = Task(
        id = id, title = title, description = "", category = null, priority = Priority.MEDIUM,
        status = TaskStatus.NOT_STARTED, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
        dueDate = due, dueTime = null, estimatedMinutes = null, completedAt = null,
        reminderMinutesBefore = null, recurrence = null, postponedCount = 0,
        subtasks = emptyList(), tags = emptyList(),
    )

    private var state by mutableStateOf(
        HomeUiState(
            greeting = Greeting.MORNING,
            today = today,
            now = LocalTime.of(9, 0),
            summary = DailySummary(
                completedToday = 1,
                dueToday = listOf(task(1, "Pay rent", today)),
                upcoming = listOf(task(2, "Dentist", today.plusDays(3))),
                openCount = 2,
                overdueCount = 0,
            ),
            rhythm = DayRhythm(),
            timeFormat = TimeFormat.TWENTY_FOUR_HOUR,
            hiddenSections = emptySet(),
        ),
    )
    private val toggled = mutableListOf<Long>()
    private val added = mutableListOf<String>()

    private fun show() {
        compose.setContent {
            LifePilotTheme {
                HomeContent(
                    state = state,
                    onOpenTask = {},
                    onAddTask = {},
                    onSeeAllTasks = {},
                    onToggleDone = { toggled += it.id },
                    onQuickAdd = { added += it },
                    onSectionVisible = { section, visible ->
                        state = state.copy(
                            hiddenSections = if (visible) state.hiddenSections - section else state.hiddenSections + section,
                        )
                    },
                )
            }
        }
    }

    @Test
    fun showsProgressTodayAndUpcomingTasks() {
        show()
        compose.onNodeWithText("Good morning").assertExists()
        compose.onNodeWithText("1 of 2 done today").assertExists()
        compose.onNodeWithText("2 open tasks").assertExists()
        compose.onNodeWithText("Pay rent").assertExists()
        compose.onNodeWithText("Dentist").assertExists()
    }

    @Test
    fun completingAndQuickAdding() {
        show()
        compose.onNodeWithContentDescription("Mark Pay rent as done").performClick()
        assertEquals(listOf(1L), toggled)

        compose.onNodeWithTag("home_quick_add").performTextInput("Call mum")
        compose.onNodeWithTag("home_quick_add").performImeAction()
        assertEquals(listOf("Call mum"), added)
    }

    @Test
    fun hiddenSectionsDisappear() {
        show()
        compose.onNodeWithContentDescription("Customize Home").performClick()
        // Tapping the label (not the small checkbox) toggles the section.
        // "Next 7 days" is also a section title behind the dialog, so pick the one in the dialog.
        compose.onNode(hasText("Next 7 days") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Done").performClick()

        assertEquals(setOf(HomeSection.UPCOMING), state.hiddenSections)
        compose.onNodeWithText("Dentist").assertDoesNotExist()
        compose.onNodeWithText("Pay rent").assertExists()
    }
}
