package com.lifepilot.feature.goals

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalProgress
import com.lifepilot.domain.model.GoalStatus
import com.lifepilot.domain.model.Milestone
import com.lifepilot.domain.model.TimeFormat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class GoalScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 26)

    private fun goal(milestones: List<Milestone> = emptyList(), target: LocalDate? = today.plusDays(5)) = Goal(
        id = 7, title = "Launch portfolio", description = "", targetDate = target, colorArgb = null,
        status = GoalStatus.ACTIVE, createdAt = Instant.EPOCH, completedAt = null, milestones = milestones,
    )

    @Test
    fun emptyListExplainsGoals() {
        compose.setContent {
            LifePilotTheme { GoalsContent(GoalsUiState(today, emptyList(), emptyList()), onBack = {}, onOpenGoal = {}, onAddGoal = {}) }
        }
        compose.onNodeWithText("No goals yet").assertIsDisplayed()
    }

    @Test
    fun cardShowsProgressStepsAndDaysLeft() {
        var opened = -1L
        val item = GoalItem(goal(), GoalProgress(done = 1, total = 2, completed = false))
        compose.setContent {
            LifePilotTheme { GoalsContent(GoalsUiState(today, listOf(item), emptyList()), onBack = {}, onOpenGoal = { opened = it }, onAddGoal = {}) }
        }
        compose.onNodeWithText("50%").assertIsDisplayed()
        compose.onNodeWithText("1 of 2 steps · 5 days left").assertIsDisplayed()
        compose.onNodeWithText("Launch portfolio").performClick()
        assertEquals(7L, opened)
    }

    @Test
    fun oneStepIsSingular() {
        val item = GoalItem(goal(target = null), GoalProgress(done = 0, total = 1, completed = false))
        compose.setContent {
            LifePilotTheme { GoalsContent(GoalsUiState(today, listOf(item), emptyList()), onBack = {}, onOpenGoal = {}, onAddGoal = {}) }
        }
        compose.onNodeWithText("0 of 1 step").assertIsDisplayed()
    }

    @Test
    fun tappingAMilestoneTogglesIt() {
        val toggled = mutableListOf<Pair<Long, Boolean>>()
        val g = goal(milestones = listOf(Milestone(3, "Pick projects", null, false)))
        compose.setContent {
            LifePilotTheme {
                GoalDetailContent(
                    state = GoalDetailUiState.Ready(g, GoalProgress(0, 1, false), emptyList(), today, LocalTime.NOON, TimeFormat.TWENTY_FOUR_HOUR),
                    onBack = {}, onEdit = {}, onAddTask = {}, onOpenTask = {}, onToggleTask = {},
                    onToggleMilestone = { id, done -> toggled += id to done },
                    onSetStatus = {}, onDelete = {},
                )
            }
        }
        compose.onNodeWithText("Pick projects").performClick()
        assertEquals(listOf(3L to true), toggled)
    }

    @Test
    fun addedMilestoneGetsTheCursor() {
        var state by mutableStateOf(GoalEditorUiState(loading = false, draft = GoalEditorDraft(title = "Run 10k")))
        compose.setContent {
            LifePilotTheme {
                GoalEditorContent(
                    state = state,
                    today = today,
                    onEdit = { change -> state = state.copy(draft = change(state.draft)) },
                    onAddMilestone = {
                        state = state.copy(draft = state.draft.copy(milestones = state.draft.milestones + MilestoneItem(state.draft.milestones.size.toLong(), "")))
                    },
                    onSave = {},
                    onClose = {},
                )
            }
        }
        compose.onNodeWithTag("goal_add_milestone").performClick()
        compose.onNodeWithTag("milestone_0").assertIsFocused()
        compose.onNodeWithTag("goal_add_milestone").performClick()
        compose.onNodeWithTag("milestone_1").assertIsFocused()
    }
}
