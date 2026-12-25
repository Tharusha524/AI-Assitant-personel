package com.lifepilot.feature.tasks.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.tasks.editor.TaskEditorScreen
import com.lifepilot.feature.tasks.list.TasksScreen
import kotlinx.serialization.Serializable

@Serializable
data object TasksRoute

/** [taskId] 0 creates a new task. */
@Serializable
data class TaskEditorRoute(val taskId: Long = 0L, val dueToday: Boolean = false)

fun NavController.navigateToTaskEditor(taskId: Long = 0L, dueToday: Boolean = false) {
    navigate(TaskEditorRoute(taskId, dueToday))
}

fun NavGraphBuilder.tasksScreen(onOpenTask: (Long) -> Unit, onAddTask: () -> Unit) {
    composable<TasksRoute> { TasksScreen(onOpenTask = onOpenTask, onAddTask = onAddTask) }
}

fun NavGraphBuilder.taskEditorScreen(onClose: () -> Unit, onOpenTask: (Long) -> Unit) {
    composable<TaskEditorRoute> { TaskEditorScreen(onClose = onClose, onOpenTask = onOpenTask) }
}
