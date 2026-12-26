package com.lifepilot.feature.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.ProjectDashboard
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.domain.repository.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class ProjectItem(val project: Project, val dashboard: ProjectDashboard)

data class ProjectsUiState(
    val today: LocalDate,
    /** Planning, active and on hold; soonest deadline first. */
    val open: List<ProjectItem>,
    /** Completed and cancelled, newest first. */
    val finished: List<ProjectItem>,
)

@HiltViewModel
class ProjectsViewModel @Inject constructor(
    projects: ProjectRepository,
    tasks: TaskRepository,
    private val time: TimeSource,
) : ViewModel() {

    val state: StateFlow<ProjectsUiState?> = combine(projects.observeProjects(), tasks.observeTasks()) { all, taskList ->
        val today = time.today()
        val items = all.map { ProjectItem(it, ProjectDashboard.of(it, taskList, today)) }
        ProjectsUiState(
            today = today,
            open = items.filter { it.project.status.isOpen }
                .sortedWith(compareBy<ProjectItem, LocalDate?>(nullsLast()) { it.project.deadline }.thenBy { it.project.createdAt }),
            finished = items.filterNot { it.project.status.isOpen }
                .sortedByDescending { it.project.completedAt ?: it.project.createdAt },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
