package com.lifepilot.feature.study.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.study.StudyScreen
import kotlinx.serialization.Serializable

/** The study helper; [documentId] (if above 0) picks that document as what to study. */
@Serializable
data class StudyRoute(val documentId: Long = -1)

fun NavController.navigateToStudy(documentId: Long = -1) = navigate(StudyRoute(documentId)) { launchSingleTop = true }

fun NavGraphBuilder.studyScreen(navController: NavController, onOpenModels: () -> Unit) {
    composable<StudyRoute> { StudyScreen(onBack = { navController.popBackStack() }, onOpenModels = onOpenModels) }
}
