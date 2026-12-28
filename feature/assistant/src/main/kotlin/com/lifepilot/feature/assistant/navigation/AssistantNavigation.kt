package com.lifepilot.feature.assistant.navigation

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.assistant.AssistantScreen
import com.lifepilot.feature.assistant.HistoryScreen
import com.lifepilot.feature.assistant.MemoryScreen
import com.lifepilot.feature.assistant.ModelsScreen
import kotlinx.serialization.Serializable

@Serializable
data object AssistantRoute

@Serializable
data object AssistantHistoryRoute

@Serializable
data object AssistantMemoryRoute

@Serializable
data object AssistantModelsRoute

/** History hands the picked conversation back to the chat through this key. */
private const val OPEN_CONVERSATION = "open_conversation"

fun NavController.navigateToAssistantModels() = navigate(AssistantModelsRoute) { launchSingleTop = true }
fun NavController.navigateToAssistantMemory() = navigate(AssistantMemoryRoute) { launchSingleTop = true }

fun NavGraphBuilder.assistantScreens(navController: NavController, onOpenRoboFace: () -> Unit = {}) {
    composable<AssistantRoute> { entry ->
        val openId by entry.savedStateHandle.getStateFlow<Long?>(OPEN_CONVERSATION, null).collectAsStateWithLifecycle()
        AssistantScreen(
            openConversationId = openId,
            onConversationOpened = { entry.savedStateHandle[OPEN_CONVERSATION] = null },
            onOpenHistory = { navController.navigate(AssistantHistoryRoute) { launchSingleTop = true } },
            onOpenMemory = { navController.navigateToAssistantMemory() },
            onOpenModels = { navController.navigateToAssistantModels() },
            onOpenRoboFace = onOpenRoboFace,
        )
    }
    composable<AssistantHistoryRoute> {
        HistoryScreen(
            onBack = { navController.popBackStack() },
            onOpen = { id ->
                navController.previousBackStackEntry?.savedStateHandle?.set(OPEN_CONVERSATION, id)
                navController.popBackStack()
            },
        )
    }
    composable<AssistantMemoryRoute> { MemoryScreen(onBack = { navController.popBackStack() }) }
    composable<AssistantModelsRoute> { ModelsScreen(onBack = { navController.popBackStack() }) }
}
