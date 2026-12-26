package com.lifepilot.feature.notes.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.notes.NoteEditorScreen
import com.lifepilot.feature.notes.NotesScreen
import kotlinx.serialization.Serializable

@Serializable
data object NotesRoute

/** [noteId] 0 creates a new note, linked to [taskId] and [projectId] when given. */
@Serializable
data class NoteEditorRoute(val noteId: Long = 0L, val taskId: Long? = null, val projectId: Long? = null)

fun NavController.navigateToNotes() = navigate(NotesRoute) { launchSingleTop = true }

fun NavController.navigateToNoteEditor(noteId: Long = 0L, taskId: Long? = null, projectId: Long? = null) =
    navigate(NoteEditorRoute(noteId, taskId, projectId))

fun NavGraphBuilder.noteScreens(onBack: () -> Unit, onOpenNote: (Long) -> Unit, onNewNote: () -> Unit) {
    composable<NotesRoute> { NotesScreen(onBack = onBack, onOpenNote = onOpenNote, onNewNote = onNewNote) }
    composable<NoteEditorRoute> { NoteEditorScreen(onClose = onBack) }
}
