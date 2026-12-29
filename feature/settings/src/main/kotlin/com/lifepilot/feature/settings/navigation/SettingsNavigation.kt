package com.lifepilot.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.settings.MoreTools
import com.lifepilot.feature.settings.NoticesScreen
import com.lifepilot.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

@Serializable
data object NoticesRoute

fun NavGraphBuilder.settingsScreen(navController: NavController, tools: MoreTools) {
    composable<SettingsRoute> {
        SettingsScreen(tools = tools.copy(onOpenNotices = { navController.navigate(NoticesRoute) { launchSingleTop = true } }))
    }
    composable<NoticesRoute> { NoticesScreen(onBack = { navController.popBackStack() }) }
}
