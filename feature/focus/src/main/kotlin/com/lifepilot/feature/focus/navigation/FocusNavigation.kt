package com.lifepilot.feature.focus.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.focus.FocusScreen
import kotlinx.serialization.Serializable

/** [taskId] picks that task for the next session. */
@Serializable
data class FocusRoute(val taskId: Long? = null)

fun NavController.navigateToFocus(taskId: Long? = null) = navigate(FocusRoute(taskId)) { launchSingleTop = true }

fun NavGraphBuilder.focusScreen(onBack: () -> Unit, onOpenTask: (Long) -> Unit) {
    composable<FocusRoute> { FocusScreen(onBack = onBack, onOpenTask = onOpenTask) }
}
