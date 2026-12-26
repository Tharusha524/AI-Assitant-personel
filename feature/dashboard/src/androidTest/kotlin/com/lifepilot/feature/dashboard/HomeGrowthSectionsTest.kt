package com.lifepilot.feature.dashboard

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.DailySummary
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class HomeGrowthSectionsTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private fun show(state: HomeUiState) {
        compose.setContent {
            LifePilotTheme {
                HomeContent(
                    state = state,
                    onOpenTask = {}, onAddTask = {}, onSeeAllTasks = {}, onToggleDone = {}, onQuickAdd = {}, onSectionVisible = { _, _ -> },
                    growth = HomeGrowthActions(
                        onStartFocus = { events += "focus" },
                        onOpenHabits = { events += "habits" },
                        onAddHabit = { events += "add_habit" },
                        onOpenGoals = { events += "goals" },
                        onOpenGoal = { events += "goal_$it" },
                        onAddGoal = { events += "add_goal" },
                    ),
                    onHabitDone = { id, done -> events += "habit_${id}_$done" },
                )
            }
        }
    }

    private fun base() = HomeUiState(
        greeting = Greeting.MORNING,
        today = LocalDate.of(2026, 12, 26),
        now = LocalTime.of(9, 0),
        summary = DailySummary(completedToday = 0, dueToday = emptyList(), upcoming = emptyList(), openCount = 0, overdueCount = 0),
        rhythm = DayRhythm(),
        timeFormat = TimeFormat.TWENTY_FOUR_HOUR,
        hiddenSections = emptySet(),
    )

    @Test
    fun habitCheckAndGoalRowWork() {
        show(
            base().copy(
                habits = listOf(HomeHabit(4, "Read 10 pages", doneToday = false, streak = 2)),
                noHabits = false,
                goals = listOf(HomeGoal(7, "Launch portfolio", 0.5f, daysLeft = 5)),
            ),
        )
        compose.onNodeWithTag("home_list").performScrollToNode(hasTestTag("home_habit_4"))
        compose.onNodeWithText("2-day streak").assertIsDisplayed()
        compose.onNodeWithTag("home_habit_4").performClick()
        compose.onNodeWithTag("home_list").performScrollToNode(hasText("Launch portfolio"))
        compose.onNodeWithText("50%").assertIsDisplayed()
        compose.onNodeWithText("Launch portfolio").performClick()
        assertEquals(listOf("habit_4_true", "goal_7"), events)
    }

    @Test
    fun emptySectionsOfferToAdd() {
        show(base())
        // The chip row scrolls sideways; the Goal chip is the last one.
        compose.onNodeWithTag("home_goal").performScrollTo().performClick()
        compose.onNodeWithTag("home_list").performScrollToNode(hasText("Set a goal and link tasks to it to see your progress here."))
        compose.onNodeWithText("Track something you want to do regularly, like reading or exercise.").assertIsDisplayed()
        assertEquals(listOf("add_goal"), events)
    }
}
