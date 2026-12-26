package com.lifepilot.feature.tasks.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.InvalidTaskException
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.TaskDraftError
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.tasks.navigation.TaskEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class EditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val draft: EditorDraft = EditorDraft(),
    /** The saved version, to know whether leaving would lose changes. */
    val original: EditorDraft = EditorDraft(),
    val errors: List<TaskDraftError> = emptyList(),
    val saving: Boolean = false,
    val missing: Boolean = false,
) {
    val hasChanges: Boolean get() = draft != original
}

sealed interface EditorEvent {
    data object Closed : EditorEvent
    data class Duplicated(val newTaskId: Long) : EditorEvent
}

@HiltViewModel
class TaskEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: TaskRepository,
    private val preferencesRepository: UserPreferencesRepository,
    goalRepository: GoalRepository,
    projectRepository: ProjectRepository,
    noteRepository: NoteRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val route = savedState.toRoute<TaskEditorRoute>()
    internal val taskId = route.taskId

    private val _state = MutableStateFlow(EditorUiState(isNew = taskId == 0L))
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Goals a task can be linked to: the active ones, plus the one it is already linked to. */
    val goals: StateFlow<List<Goal>> = combine(goalRepository.observeGoals(), _state) { goals, state ->
        goals.filter { it.isActive || it.id == state.draft.goalId }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Projects a task can belong to: the open ones, plus the one it already belongs to. */
    val projects: StateFlow<List<Project>> = combine(projectRepository.observeProjects(), _state) { projects, state ->
        projects.filter { it.status.isOpen || it.id == state.draft.projectId }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Notes linked to this task (none for a new task: a note needs the task to exist). */
    val notes: StateFlow<List<Note>> = noteRepository.observeNotes().map { all -> all.filter { taskId != 0L && it.taskId == taskId } }
        .distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val timeFormat: StateFlow<TimeFormat> = preferencesRepository.preferences.map { it.timeFormat }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimeFormat.SYSTEM)

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val today: LocalDate get() = time.today()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val restored = savedState.get<String>(KEY_DRAFT)?.let(EditorDraft::decode)
        val restoredOriginal = savedState.get<String>(KEY_ORIGINAL)?.let(EditorDraft::decode)
        if (restored != null && restoredOriginal != null) {
            _state.update { it.copy(loading = false, draft = restored, original = restoredOriginal) }
            return
        }
        val original = if (taskId == 0L) {
            newTaskDraft(preferencesRepository.preferences.first().defaultReminderMinutes)
        } else {
            val task = repository.observeTask(taskId).first()
            if (task == null) {
                _state.update { it.copy(loading = false, missing = true) }
                return
            }
            EditorDraft.from(task)
        }
        savedState[KEY_ORIGINAL] = original.encode()
        savedState[KEY_DRAFT] = original.encode()
        _state.update { it.copy(loading = false, draft = original, original = original) }
    }

    private fun newTaskDraft(defaultReminder: Int?): EditorDraft {
        val now = time.zonedNow()
        if (route.withReminder) {
            // The next full hour; late at night, 9:00 tomorrow.
            val nextHour = now.toLocalTime().hour + 1
            val (day, minute) = if (nextHour <= LAST_REMINDER_HOUR) {
                now.toLocalDate() to nextHour * 60
            } else {
                now.toLocalDate().plusDays(1) to MORNING_HOUR * 60
            }
            return EditorDraft(
                dueEpochDay = day.toEpochDay(),
                dueMinute = minute,
                reminderMinutes = defaultReminder ?: 0,
                goalId = route.goalId,
                projectId = route.projectId,
            )
        }
        val day = when {
            route.dueEpochDay != null -> route.dueEpochDay
            route.dueToday -> now.toLocalDate().toEpochDay()
            else -> null
        }
        return EditorDraft(dueEpochDay = day, reminderMinutes = defaultReminder, goalId = route.goalId, projectId = route.projectId)
    }

    fun edit(transform: (EditorDraft) -> EditorDraft) {
        _state.update { current ->
            val next = transform(current.draft)
            savedState[KEY_DRAFT] = next.encode()
            // Clear old errors as the user fixes things.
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
                val draft = current.draft.toTaskDraft()
                if (current.isNew) repository.create(draft) else repository.update(taskId, draft)
                markSaved()
                _events.send(EditorEvent.Closed)
            } catch (e: InvalidTaskException) {
                _state.update { it.copy(saving = false, errors = e.errors) }
            }
        }
    }

    fun delete() {
        if (taskId == 0L) return
        viewModelScope.launch {
            repository.delete(taskId)
            markSaved()
            _events.send(EditorEvent.Closed)
        }
    }

    fun duplicate() {
        if (taskId == 0L) return
        viewModelScope.launch {
            repository.duplicate(taskId)?.let { _events.send(EditorEvent.Duplicated(it)) }
        }
    }

    /** Complete or reopen straight from the editor; saves any other edits first. */
    fun toggleComplete() {
        val done = _state.value.draft.status == TaskStatus.COMPLETED
        if (taskId == 0L) {
            edit { it.copy(status = if (done) TaskStatus.NOT_STARTED else TaskStatus.COMPLETED) }
            return
        }
        viewModelScope.launch {
            val current = _state.value
            if (current.hasChanges && validate(current.draft).isEmpty()) {
                repository.update(taskId, current.draft.toTaskDraft())
            }
            if (done) repository.reopen(taskId) else repository.complete(taskId)
            markSaved()
            _events.send(EditorEvent.Closed)
        }
    }

    fun createCategory(name: String, colorArgb: Int?) {
        viewModelScope.launch {
            val id = repository.createCategory(name, colorArgb)
            edit { it.copy(categoryId = id) }
        }
    }

    private fun markSaved() {
        savedState.remove<String>(KEY_DRAFT)
        savedState.remove<String>(KEY_ORIGINAL)
        _state.update { it.copy(original = it.draft, saving = false) }
    }

    private fun validate(draft: EditorDraft): List<TaskDraftError> = draft.toTaskDraft().normalized().validate()

    companion object {
        private const val KEY_DRAFT = "editor_draft"
        private const val KEY_ORIGINAL = "editor_original"
        private const val LAST_REMINDER_HOUR = 23
        private const val MORNING_HOUR = 9
    }
}
