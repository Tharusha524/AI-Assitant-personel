package com.lifepilot.feature.projects.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.projects.ProjectDetailScreen
import com.lifepilot.feature.projects.ProjectEditorScreen
import com.lifepilot.feature.projects.ProjectsScreen
import kotlinx.serialization.Serializable

@Serializable
data object ProjectsRoute

@Serializable
data class ProjectDetailRoute(val projectId: Long)

/** [projectId] 0 creates a new project. */
@Serializable
data class ProjectEditorRoute(val projectId: Long = 0L)

fun NavController.navigateToProjects() = navigate(ProjectsRoute) { launchSingleTop = true }

fun NavController.navigateToProject(projectId: Long) = navigate(ProjectDetailRoute(projectId))

fun NavController.navigateToProjectEditor(projectId: Long = 0L) = navigate(ProjectEditorRoute(projectId))

fun NavGraphBuilder.projectScreens(
    onBack: () -> Unit,
    onOpenProject: (Long) -> Unit,
    onEditProject: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddTask: (projectId: Long) -> Unit,
    onOpenNote: (Long) -> Unit,
    onAddNote: (projectId: Long) -> Unit,
) {
    composable<ProjectsRoute> { ProjectsScreen(onBack = onBack, onOpenProject = onOpenProject, onAddProject = { onEditProject(0L) }) }
    composable<ProjectDetailRoute> {
        ProjectDetailScreen(
            onBack = onBack,
            onEdit = onEditProject,
            onOpenTask = onOpenTask,
            onAddTask = onAddTask,
            onOpenNote = onOpenNote,
            onAddNote = onAddNote,
        )
    }
    composable<ProjectEditorRoute> { ProjectEditorScreen(onClose = onBack) }
}
