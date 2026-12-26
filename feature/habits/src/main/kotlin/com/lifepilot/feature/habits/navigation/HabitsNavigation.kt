package com.lifepilot.feature.habits.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.habits.HabitEditorScreen
import com.lifepilot.feature.habits.HabitsScreen
import kotlinx.serialization.Serializable

@Serializable
data object HabitsRoute

/** [habitId] 0 creates a new habit. */
@Serializable
data class HabitEditorRoute(val habitId: Long = 0L)

fun NavController.navigateToHabits() = navigate(HabitsRoute) { launchSingleTop = true }

fun NavController.navigateToHabitEditor(habitId: Long = 0L) = navigate(HabitEditorRoute(habitId))

fun NavGraphBuilder.habitScreens(onBack: () -> Unit, onEditHabit: (Long) -> Unit) {
    composable<HabitsRoute> { HabitsScreen(onBack = onBack, onOpenHabit = onEditHabit, onAddHabit = { onEditHabit(0L) }) }
    composable<HabitEditorRoute> { HabitEditorScreen(onClose = onBack) }
}
