package com.lifepilot.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.settings.MoreTools
import com.lifepilot.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsScreen(tools: MoreTools) {
    composable<SettingsRoute> { SettingsScreen(tools = tools) }
}
