package com.lifepilot.feature.roboface.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.feature.roboface.RoboFaceScreen
import com.lifepilot.feature.roboface.RoboFaceSettingsScreen
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** The talking face: a full-screen way to speak with the assistant. [taskId] shows that task's reminder, [checkIn] says that check-in. */
@Serializable
data class RoboFaceRoute(val taskId: Long? = null, val checkIn: CheckInKind? = null)

@Serializable
data object RoboFaceSettingsRoute

fun NavController.navigateToRoboFace(taskId: Long? = null, checkIn: CheckInKind? = null) = navigate(RoboFaceRoute(taskId, checkIn)) {
    // A new reminder or check-in replaces a RoboFace that is already open instead of stacking on it.
    val withMessage = taskId != null || checkIn != null
    if (withMessage) popUpTo<RoboFaceRoute> { inclusive = true }
    launchSingleTop = !withMessage
}

fun NavGraphBuilder.roboFaceScreens(navController: NavController, onOpenTask: (Long) -> Unit, onPlanDay: (LocalDate) -> Unit) {
    composable<RoboFaceRoute> {
        RoboFaceScreen(
            onBack = { navController.popBackStack() },
            onOpenSettings = { navController.navigate(RoboFaceSettingsRoute) { launchSingleTop = true } },
            onOpenTask = onOpenTask,
            onPlanDay = onPlanDay,
        )
    }
    composable<RoboFaceSettingsRoute> { RoboFaceSettingsScreen(onBack = { navController.popBackStack() }) }
}
