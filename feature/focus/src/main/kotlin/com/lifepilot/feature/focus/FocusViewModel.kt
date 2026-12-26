package com.lifepilot.feature.focus

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.FocusStats
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.repository.FocusRepository
import com.lifepilot.domain.repository.FocusTimer
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.focus.navigation.FocusRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

data class FocusUiState(
    val running: FocusSession?,
    /** The task of the running session, or the one picked for the next. */
    val task: Task?,
    /** What the start button will start. */
    val nextKind: FocusKind,
    val focusMinutes: Int,
    val breakMinutes: Int,
    /** Open tasks, for the picker. */
    val openTasks: List<Task>,
    val stats: FocusStats,
    /** Focus minutes on the shown task so far. */
    val taskMinutes: Long,
)

@HiltViewModel
class FocusViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val timer: FocusTimer,
    sessions: FocusRepository,
    tasks: TaskRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private data class Choice(val taskId: Long?, val kind: FocusKind?)

    // The user's picks for the next session. Kind null means "work it out" (break after focus).
    private val choice = MutableStateFlow(Choice(savedState.toRoute<FocusRoute>().taskId, kind = null))

    val state: StateFlow<FocusUiState?> = combine(
        sessions.observeSessions(),
        tasks.observeTasks(),
        preferences.preferences,
        choice,
    ) { all, taskList, prefs, picked ->
        val now = time.now()
        val running = all.firstOrNull { it.endedAt == null }
        val last = all.firstOrNull { it.endedAt != null }
        // After a focus session that ran to the end, suggest a break; otherwise focus.
        val suggested = if (last?.kind == FocusKind.FOCUS && last.completed) FocusKind.BREAK else FocusKind.FOCUS
        val taskId = running?.taskId ?: picked.taskId
        val today = now.atZone(time.zone()).toLocalDate()
        FocusUiState(
            running = running,
            task = taskId?.let { id -> taskList.firstOrNull { it.id == id } },
            nextKind = picked.kind ?: suggested,
            focusMinutes = prefs.focusMinutes,
            breakMinutes = prefs.breakMinutes,
            openTasks = taskList.filter { it.isOpen }.sortedWith(compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }.thenBy { it.title }),
            stats = FocusStats.of(all, now, time.zone(), today.with(TemporalAdjusters.previousOrSame(prefs.firstDayOfWeek))),
            taskMinutes = taskId?.let { FocusStats.minutesByTask(all, now)[it] } ?: 0L,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun pickTask(taskId: Long?) = choice.update { it.copy(taskId = taskId) }

    fun pickKind(kind: FocusKind) = choice.update { it.copy(kind = kind) }

    /** Lengths are saved as the defaults, so the next session starts the same way. */
    fun setMinutes(kind: FocusKind, minutes: Int) {
        viewModelScope.launch {
            preferences.update { if (kind == FocusKind.FOCUS) it.copy(focusMinutes = minutes) else it.copy(breakMinutes = minutes) }
        }
    }

    fun start() {
        val current = state.value ?: return
        val minutes = if (current.nextKind == FocusKind.FOCUS) current.focusMinutes else current.breakMinutes
        // A break keeps the task, so "focus again" afterwards continues on it.
        val taskId = current.task?.id
        viewModelScope.launch {
            timer.start(current.nextKind, minutes, taskId)
            choice.update { it.copy(kind = null) }
        }
    }

    fun stop() {
        viewModelScope.launch { timer.stop() }
    }

    /** Called when the countdown reaches zero on screen, and when the screen comes back. */
    fun refresh() {
        viewModelScope.launch { timer.refresh() }
    }
}
