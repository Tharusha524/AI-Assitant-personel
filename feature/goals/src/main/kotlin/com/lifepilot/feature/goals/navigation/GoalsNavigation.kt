package com.lifepilot.feature.goals.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.goals.GoalDetailScreen
import com.lifepilot.feature.goals.GoalEditorScreen
import com.lifepilot.feature.goals.GoalsScreen
import kotlinx.serialization.Serializable

@Serializable
data object GoalsRoute

@Serializable
data class GoalDetailRoute(val goalId: Long)

/** [goalId] 0 creates a new goal. */
@Serializable
data class GoalEditorRoute(val goalId: Long = 0L)

fun NavController.navigateToGoals() = navigate(GoalsRoute) { launchSingleTop = true }

fun NavController.navigateToGoal(goalId: Long) = navigate(GoalDetailRoute(goalId))

fun NavController.navigateToGoalEditor(goalId: Long = 0L) = navigate(GoalEditorRoute(goalId))

fun NavGraphBuilder.goalScreens(
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onEditGoal: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddTask: (goalId: Long) -> Unit,
) {
    composable<GoalsRoute> { GoalsScreen(onBack = onBack, onOpenGoal = onOpenGoal, onAddGoal = { onEditGoal(0L) }) }
    composable<GoalDetailRoute> {
        GoalDetailScreen(onBack = onBack, onEdit = onEditGoal, onOpenTask = onOpenTask, onAddTask = onAddTask)
    }
    composable<GoalEditorRoute> { GoalEditorScreen(onClose = onBack) }
}
