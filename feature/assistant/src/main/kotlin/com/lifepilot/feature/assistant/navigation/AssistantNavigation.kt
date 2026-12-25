package com.lifepilot.feature.assistant.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.assistant.AssistantScreen
import kotlinx.serialization.Serializable

@Serializable
data object AssistantRoute

fun NavGraphBuilder.assistantScreen() {
    composable<AssistantRoute> { AssistantScreen() }
}
