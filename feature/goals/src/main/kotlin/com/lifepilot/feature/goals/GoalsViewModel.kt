package com.lifepilot.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalProgress
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.domain.repository.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class GoalItem(val goal: Goal, val progress: GoalProgress)

data class GoalsUiState(
    val today: LocalDate,
    val active: List<GoalItem>,
    /** Completed and archived goals, newest first. */
    val finished: List<GoalItem>,
)

@HiltViewModel
class GoalsViewModel @Inject constructor(
    goals: GoalRepository,
    tasks: TaskRepository,
    private val time: TimeSource,
) : ViewModel() {

    val state: StateFlow<GoalsUiState?> = combine(goals.observeGoals(), tasks.observeTasks()) { all, taskList ->
        val items = all.map { GoalItem(it, GoalProgress.of(it, taskList)) }
        GoalsUiState(
            today = time.today(),
            // Soonest target first; goals without a date after, oldest first.
            active = items.filter { it.goal.isActive }
                .sortedWith(compareBy<GoalItem, LocalDate?>(nullsLast()) { it.goal.targetDate }.thenBy { it.goal.createdAt }),
            finished = items.filterNot { it.goal.isActive }
                .sortedByDescending { it.goal.completedAt ?: it.goal.createdAt },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
