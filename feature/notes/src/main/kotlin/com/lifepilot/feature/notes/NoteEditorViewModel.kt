package com.lifepilot.feature.notes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.InvalidNoteException
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.NoteDraftError
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.feature.notes.navigation.NoteEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject

/** The editor's working copy; plain data so it survives rotation and process death. */
@Serializable
data class NoteEditorDraft(
    val title: String = "",
    val body: String = "",
    val categoryId: Long? = null,
    val taskId: Long? = null,
    val projectId: Long? = null,
    val pinned: Boolean = false,
) {
    fun toNoteDraft() = NoteDraft(title, body, categoryId, taskId, projectId, pinned)

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): NoteEditorDraft? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        fun from(note: Note) = NoteEditorDraft(note.title, note.body, note.category?.id, note.taskId, note.projectId, note.pinned)
    }
}

data class NoteEditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val missing: Boolean = false,
    val draft: NoteEditorDraft = NoteEditorDraft(),
    val original: NoteEditorDraft = NoteEditorDraft(),
    val errors: List<NoteDraftError> = emptyList(),
    val saving: Boolean = false,
    val updatedAt: Instant? = null,
) {
    val hasChanges: Boolean get() = draft != original
}

/** What a note can be linked to. */
data class NoteLinkOptions(
    val categories: List<Category> = emptyList(),
    /** Open projects, plus the linked one. */
    val projects: List<Project> = emptyList(),
    /** Open tasks, plus the linked one. */
    val tasks: List<Task> = emptyList(),
)

@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val notes: NoteRepository,
    tasks: TaskRepository,
    projects: ProjectRepository,
) : ViewModel() {

    private val route = savedState.toRoute<NoteEditorRoute>()
    private val noteId = route.noteId

    private val _state = MutableStateFlow(NoteEditorUiState(isNew = noteId == 0L))
    val state: StateFlow<NoteEditorUiState> = _state.asStateFlow()

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    val options: StateFlow<NoteLinkOptions> = combine(
        tasks.observeCategories(),
        projects.observeProjects(),
        tasks.observeTasks(),
        _state,
    ) { categories, projectList, taskList, current ->
        NoteLinkOptions(
            categories = categories,
            projects = projectList.filter { it.status.isOpen || it.id == current.draft.projectId },
            tasks = taskList.filter { it.isOpen || it.id == current.draft.taskId }.sortedBy { it.title.lowercase() },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteLinkOptions())

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val restored = savedState.get<String>(KEY_DRAFT)?.let(NoteEditorDraft::decode)
        val restoredOriginal = savedState.get<String>(KEY_ORIGINAL)?.let(NoteEditorDraft::decode)
        if (restored != null && restoredOriginal != null) {
            _state.update { it.copy(loading = false, draft = restored, original = restoredOriginal) }
            return
        }
        var updatedAt: Instant? = null
        val original = if (noteId == 0L) {
            NoteEditorDraft(taskId = route.taskId, projectId = route.projectId)
        } else {
            val note = notes.observeNote(noteId).first()
            if (note == null) {
                _state.update { it.copy(loading = false, missing = true) }
                return
            }
            updatedAt = note.updatedAt
            NoteEditorDraft.from(note)
        }
        savedState[KEY_ORIGINAL] = original.encode()
        savedState[KEY_DRAFT] = original.encode()
        _state.update { it.copy(loading = false, draft = original, original = original, updatedAt = updatedAt) }
    }

    fun edit(transform: (NoteEditorDraft) -> NoteEditorDraft) {
        _state.update { current ->
            val next = transform(current.draft)
            savedState[KEY_DRAFT] = next.encode()
            current.copy(draft = next, errors = if (current.errors.isEmpty()) emptyList() else validate(next))
        }
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val errors = validate(current.draft)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val draft = current.draft.toNoteDraft()
                if (current.isNew) notes.create(draft) else notes.update(noteId, draft)
                finish()
            } catch (e: InvalidNoteException) {
                _state.update { it.copy(saving = false, errors = e.errors) }
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            if (noteId != 0L) notes.delete(noteId)
            finish()
        }
    }

    private suspend fun finish() {
        savedState.remove<String>(KEY_DRAFT)
        savedState.remove<String>(KEY_ORIGINAL)
        _state.update { it.copy(saving = false, original = it.draft) }
        _closed.send(Unit)
    }

    private fun validate(draft: NoteEditorDraft) = draft.toNoteDraft().normalized().validate()

    private companion object {
        const val KEY_DRAFT = "note_editor_draft"
        const val KEY_ORIGINAL = "note_editor_original"
    }
}
