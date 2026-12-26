package com.lifepilot.feature.dashboard.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.dashboard.HomeGrowthActions
import com.lifepilot.feature.dashboard.HomeScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onOpenTask: (Long) -> Unit,
    onAddTask: () -> Unit,
    onSeeAllTasks: () -> Unit,
    onPlanDay: () -> Unit,
    onAddReminder: () -> Unit,
    growth: HomeGrowthActions,
) {
    composable<HomeRoute> {
        HomeScreen(
            onOpenTask = onOpenTask,
            onAddTask = onAddTask,
            onSeeAllTasks = onSeeAllTasks,
            onPlanDay = onPlanDay,
            onAddReminder = onAddReminder,
            growth = growth,
        )
    }
}
