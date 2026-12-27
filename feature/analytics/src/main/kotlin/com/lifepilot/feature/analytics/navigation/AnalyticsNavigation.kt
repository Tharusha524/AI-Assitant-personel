package com.lifepilot.feature.analytics.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.analytics.AnalyticsScreen
import kotlinx.serialization.Serializable

@Serializable
data object AnalyticsRoute

fun NavController.navigateToAnalytics() = navigate(AnalyticsRoute) { launchSingleTop = true }

fun NavGraphBuilder.analyticsScreen(onBack: () -> Unit) {
    composable<AnalyticsRoute> { AnalyticsScreen(onBack = onBack) }
}
