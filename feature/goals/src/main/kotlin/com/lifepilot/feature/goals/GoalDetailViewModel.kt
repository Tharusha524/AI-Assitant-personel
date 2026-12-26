package com.lifepilot.feature.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalProgress
import com.lifepilot.domain.model.GoalStatus
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.goals.navigation.GoalDetailRoute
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

sealed interface GoalDetailUiState {
    data object Loading : GoalDetailUiState
    data object Missing : GoalDetailUiState
    data class Ready(
        val goal: Goal,
        val progress: GoalProgress,
        /** Open tasks first (by due date), then done and cancelled ones. */
        val tasks: List<Task>,
        val today: LocalDate,
        val now: LocalTime,
        val timeFormat: TimeFormat,
    ) : GoalDetailUiState
}

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val goals: GoalRepository,
    private val tasks: TaskRepository,
    preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    val goalId = savedState.toRoute<GoalDetailRoute>().goalId

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    val state: StateFlow<GoalDetailUiState> = combine(
        goals.observeGoal(goalId),
        tasks.observeTasks(),
        preferences.preferences,
    ) { goal, all, prefs ->
        if (goal == null) return@combine GoalDetailUiState.Missing
        val now = time.zonedNow()
        val linked = all.filter { it.goalId == goalId }
        GoalDetailUiState.Ready(
            goal = goal,
            progress = GoalProgress.of(goal, all),
            tasks = linked.sortedWith(
                compareBy<Task> { !it.isOpen }
                    .thenBy(nullsLast<LocalDate>()) { it.dueDate }
                    .thenBy { it.createdAt },
            ),
            today = now.toLocalDate(),
            now = now.toLocalTime(),
            timeFormat = prefs.timeFormat,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalDetailUiState.Loading)

    fun setMilestoneDone(milestoneId: Long, done: Boolean) {
        viewModelScope.launch { goals.setMilestoneDone(milestoneId, done) }
    }

    fun setStatus(status: GoalStatus) {
        viewModelScope.launch { goals.setStatus(goalId, status) }
    }

    fun delete() {
        viewModelScope.launch {
            goals.delete(goalId)
            _closed.send(Unit)
        }
    }

    fun toggleTaskDone(task: Task) {
        viewModelScope.launch {
            if (task.status == TaskStatus.COMPLETED) tasks.reopen(task.id) else tasks.complete(task.id)
        }
    }
}
