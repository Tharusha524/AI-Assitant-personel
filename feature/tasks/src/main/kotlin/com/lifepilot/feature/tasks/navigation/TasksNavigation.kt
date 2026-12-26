package com.lifepilot.feature.tasks.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.tasks.editor.TaskEditorScreen
import com.lifepilot.feature.tasks.list.TasksScreen
import kotlinx.serialization.Serializable

@Serializable
data object TasksRoute

/**
 * [taskId] 0 creates a new task. [dueToday] starts it due today; [withReminder] also gives it
 * the next full hour and a reminder (the Home "Reminder" action). [dueEpochDay] starts it on
 * that day (from the calendar). [goalId] and [projectId] link the new task to that goal or project.
 */
@Serializable
data class TaskEditorRoute(
    val taskId: Long = 0L,
    val dueToday: Boolean = false,
    val withReminder: Boolean = false,
    val dueEpochDay: Long? = null,
    val goalId: Long? = null,
    val projectId: Long? = null,
)

fun NavController.navigateToTaskEditor(
    taskId: Long = 0L,
    dueToday: Boolean = false,
    withReminder: Boolean = false,
    dueEpochDay: Long? = null,
    goalId: Long? = null,
    projectId: Long? = null,
) {
    navigate(TaskEditorRoute(taskId, dueToday, withReminder, dueEpochDay, goalId, projectId))
}

fun NavGraphBuilder.tasksScreen(onOpenTask: (Long) -> Unit, onAddTask: () -> Unit) {
    composable<TasksRoute> { TasksScreen(onOpenTask = onOpenTask, onAddTask = onAddTask) }
}

fun NavGraphBuilder.taskEditorScreen(
    onClose: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onStartFocus: (Long) -> Unit,
    onOpenNote: (Long) -> Unit,
    onAddNote: (taskId: Long) -> Unit,
) {
    composable<TaskEditorRoute> {
        TaskEditorScreen(
            onClose = onClose,
            onOpenTask = onOpenTask,
            onStartFocus = onStartFocus,
            onOpenNote = onOpenNote,
            onAddNote = onAddNote,
        )
    }
}
