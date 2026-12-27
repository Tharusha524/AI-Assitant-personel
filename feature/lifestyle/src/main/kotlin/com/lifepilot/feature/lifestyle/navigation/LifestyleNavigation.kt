package com.lifepilot.feature.lifestyle.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.lifestyle.LifestyleScreen
import kotlinx.serialization.Serializable

@Serializable
data object LifestyleRoute

fun NavController.navigateToLifestyle() = navigate(LifestyleRoute) { launchSingleTop = true }

fun NavGraphBuilder.lifestyleScreen(onBack: () -> Unit) {
    composable<LifestyleRoute> { LifestyleScreen(onBack = onBack) }
}
