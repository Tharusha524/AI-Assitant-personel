package com.lifepilot.feature.tasks

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.feature.tasks.editor.EditorDraft
import com.lifepilot.feature.tasks.editor.EditorUiState
import com.lifepilot.feature.tasks.editor.TaskEditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TaskEditorContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 26)
    private var state by mutableStateOf(EditorUiState(loading = false))
    private var saved = false
    private var closed = false
    private var deleted = false

    private fun show(initial: EditorUiState) {
        state = initial
        compose.setContent {
            LifePilotTheme {
                TaskEditorContent(
                    state = state,
                    categories = emptyList(),
                    timeFormat = TimeFormat.TWELVE_HOUR,
                    today = today,
                    onEdit = { change -> state = state.copy(draft = change(state.draft)) },
                    onSave = { saved = true },
                    onClose = { closed = true },
                    onDelete = { deleted = true },
                    onDuplicate = {},
                    onToggleComplete = {},
                    onCreateCategory = { _, _ -> },
                )
            }
        }
    }

    @Test
    fun creatingATaskFillsTheDraftAndSaves() {
        show(EditorUiState(loading = false, isNew = true))
        compose.onNodeWithTag("editor_title").performTextInput("Finish report")
        compose.onNodeWithText("Urgent").performClick()
        compose.onNodeWithText("Tomorrow").performClick()
        compose.onNodeWithTag("editor_add_subtask").performScrollTo().performTextInput("Write intro")
        compose.onNodeWithTag("editor_add_subtask").performImeAction()

        val draft = state.draft
        assertEquals("Finish report", draft.title)
        assertEquals(Priority.URGENT, draft.priority)
        assertEquals(today.plusDays(1), draft.dueDate)
        assertEquals(listOf("Write intro"), draft.subtasks.map { it.title })

        compose.onNodeWithTag("editor_save").performClick()
        assertTrue(saved)
    }

    @Test
    fun leavingWithUnsavedChangesAsksFirst() {
        show(EditorUiState(loading = false, isNew = true))
        compose.onNodeWithTag("editor_title").performTextInput("Draft")
        compose.onNodeWithContentDescription("Close").performClick()

        // Not closed yet: the discard dialog is showing.
        assertFalse(closed)
        compose.onNodeWithText("Keep editing").performClick()
        assertFalse(closed)
        assertEquals("Draft", state.draft.title)

        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Discard").performClick()
        assertTrue(closed)
    }

    @Test
    fun closingWithoutChangesClosesStraightAway() {
        val saved = EditorDraft(title = "Saved task")
        show(EditorUiState(loading = false, isNew = false, draft = saved, original = saved))
        compose.onNodeWithContentDescription("Close").performClick()
        assertTrue(closed)
    }

    @Test
    fun deletingAsksForConfirmation() {
        val saved = EditorDraft(title = "Old task")
        show(EditorUiState(loading = false, isNew = false, draft = saved, original = saved))
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertFalse("Nothing is deleted before confirming", deleted)

        compose.onNodeWithText("Delete task?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertFalse(deleted)

        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("Delete").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertTrue(deleted)
    }
}
