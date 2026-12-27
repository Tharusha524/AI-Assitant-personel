package com.lifepilot.feature.documents.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.documents.DocumentAiScreen
import com.lifepilot.feature.documents.DocumentDetailScreen
import com.lifepilot.feature.documents.DocumentsScreen
import kotlinx.serialization.Serializable

@Serializable
data object DocumentsRoute

/** [chunk] scrolls to that part of the document, when opened from a search result. */
@Serializable
data class DocumentRoute(val id: Long, val chunk: Int = -1)

/** An AI tool for one document: [tool] is a [com.lifepilot.feature.documents.DocumentTool] name. */
@Serializable
data class DocumentAiRoute(val documentId: Long, val tool: String)

fun NavController.navigateToDocuments() = navigate(DocumentsRoute) { launchSingleTop = true }

fun NavController.navigateToDocument(id: Long, chunk: Int = -1) = navigate(DocumentRoute(id, chunk))

fun NavGraphBuilder.documentScreens(
    navController: NavController,
    onOpenNote: (Long) -> Unit,
    onOpenMemory: () -> Unit,
    onStudy: (documentId: Long) -> Unit,
    onOpenModels: () -> Unit,
) {
    composable<DocumentsRoute> {
        DocumentsScreen(
            onBack = { navController.popBackStack() },
            onOpenDocument = { id, chunk -> navController.navigateToDocument(id, chunk ?: -1) },
            onOpenNote = onOpenNote,
            onOpenMemory = onOpenMemory,
        )
    }
    composable<DocumentRoute> {
        DocumentDetailScreen(
            onBack = { navController.popBackStack() },
            onTool = { id, tool -> navController.navigate(DocumentAiRoute(id, tool.name)) },
            onStudy = onStudy,
        )
    }
    composable<DocumentAiRoute> {
        DocumentAiScreen(
            onBack = { navController.popBackStack() },
            onOpenSource = { id, chunk -> navController.navigateToDocument(id, chunk) },
            onOpenModels = onOpenModels,
        )
    }
}
