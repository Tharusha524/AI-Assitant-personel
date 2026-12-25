package com.lifepilot.feature.tasks.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskFilter
import com.lifepilot.domain.model.TaskSort
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TaskView
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.applyFilter
import com.lifepilot.domain.repository.CompletionResult
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class TasksUiState(
    val tasks: List<Task>,
    val filter: TaskFilter,
    val categories: List<Category>,
    val tags: List<String>,
    val hasAnyTasks: Boolean,
    val today: LocalDate,
    val now: LocalTime,
    val timeFormat: TimeFormat,
)

sealed interface TasksEvent {
    data class Completed(val result: CompletionResult, val title: String) : TasksEvent
}

@HiltViewModel
class TasksViewModel @Inject constructor(
    private val repository: TaskRepository,
    preferencesRepository: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val filter = MutableStateFlow(TaskFilter())
    private val clockTick = MutableStateFlow(0)

    private val _events = Channel<TasksEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<TasksUiState?> = combine(
        repository.observeTasks(),
        repository.observeCategories(),
        filter,
        preferencesRepository.preferences.map { it.timeFormat },
        clockTick,
    ) { tasks, categories, filter, timeFormat, _ ->
        val now = time.zonedNow()
        TasksUiState(
            tasks = tasks.applyFilter(filter, now.toLocalDate()),
            filter = filter,
            categories = categories,
            tags = tasks.flatMap { t -> t.tags.map { it.name } }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() },
            hasAnyTasks = tasks.isNotEmpty(),
            today = now.toLocalDate(),
            now = now.toLocalTime(),
            timeFormat = timeFormat,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshClock() = clockTick.update { it + 1 }

    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun setView(view: TaskView) = filter.update { it.copy(view = view) }
    fun setSort(sort: TaskSort) = filter.update { it.copy(sort = sort) }
    fun togglePriority(priority: Priority) = filter.update {
        it.copy(priorities = if (priority in it.priorities) it.priorities - priority else it.priorities + priority)
    }
    fun setCategory(id: Long?) = filter.update { it.copy(categoryId = id) }
    fun setTag(tag: String?) = filter.update { it.copy(tag = tag) }
    fun clearExtraFilters() = filter.update { it.copy(priorities = emptySet(), categoryId = null, tag = null) }

    fun toggleDone(task: Task) {
        viewModelScope.launch {
            if (task.status == TaskStatus.COMPLETED) {
                repository.reopen(task.id)
            } else {
                repository.complete(task.id)?.let { _events.send(TasksEvent.Completed(it, task.title)) }
            }
        }
    }

    fun undoComplete(result: CompletionResult) {
        viewModelScope.launch { repository.undoComplete(result) }
    }

    fun createCategory(name: String, colorArgb: Int?) {
        viewModelScope.launch { repository.createCategory(name, colorArgb) }
    }

    fun deleteCategory(category: Category) {
        viewModelScope.launch {
            repository.deleteCategory(category.id)
            if (filter.value.categoryId == category.id) setCategory(null)
        }
    }
}
