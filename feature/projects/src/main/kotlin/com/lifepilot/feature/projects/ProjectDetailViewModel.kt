package com.lifepilot.feature.projects

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.ProjectDashboard
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.projects.navigation.ProjectDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

sealed interface ProjectDetailUiState {
    data object Loading : ProjectDetailUiState
    data object Missing : ProjectDetailUiState
    data class Ready(
        val project: Project,
        val dashboard: ProjectDashboard,
        /** Open tasks first (by due date), then done and cancelled ones. */
        val tasks: List<Task>,
        /** Pinned first, then the most recently changed. */
        val notes: List<Note>,
        val today: LocalDate,
        val now: LocalTime,
        val timeFormat: TimeFormat,
    ) : ProjectDetailUiState
}

@HiltViewModel
class ProjectDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val projects: ProjectRepository,
    private val tasks: TaskRepository,
    notes: NoteRepository,
    preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    val projectId = savedState.toRoute<ProjectDetailRoute>().projectId

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    val state: StateFlow<ProjectDetailUiState> = combine(
        projects.observeProject(projectId),
        tasks.observeTasks(),
        notes.observeNotes(),
        preferences.preferences,
    ) { project, allTasks, allNotes, prefs ->
        if (project == null) return@combine ProjectDetailUiState.Missing
        val now = time.zonedNow()
        val today = now.toLocalDate()
        ProjectDetailUiState.Ready(
            project = project,
            dashboard = ProjectDashboard.of(project, allTasks, today),
            tasks = allTasks.filter { it.projectId == projectId }.sortedWith(
                compareBy<Task> { !it.isOpen }
                    .thenBy(nullsLast<LocalDate>()) { it.dueDate }
                    .thenBy { it.createdAt },
            ),
            notes = allNotes.filter { it.projectId == projectId },
            today = today,
            now = now.toLocalTime(),
            timeFormat = prefs.timeFormat,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProjectDetailUiState.Loading)

    fun setMilestoneDone(milestoneId: Long, done: Boolean) {
        viewModelScope.launch { projects.setMilestoneDone(milestoneId, done) }
    }

    fun setStatus(status: ProjectStatus) {
        viewModelScope.launch { projects.setStatus(projectId, status) }
    }

    fun delete() {
        viewModelScope.launch {
            projects.delete(projectId)
            _closed.send(Unit)
        }
    }

    fun toggleTaskDone(task: Task) {
        viewModelScope.launch {
            if (task.status == TaskStatus.COMPLETED) tasks.reopen(task.id) else tasks.complete(task.id)
        }
    }
}
