package com.lifepilot.feature.calendar.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.DayPlan
import com.lifepilot.domain.model.DayPlanner
import com.lifepilot.domain.model.PlanSettings
import com.lifepilot.domain.model.SchedulingStrategy
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.DueChange
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.calendar.navigation.PlanRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Choices that apply to this plan only; the saved preferences stay as they are. */
data class PlanOptions(
    val strategy: SchedulingStrategy? = null,
    val useWorkHours: Boolean? = null,
    val breaks: Boolean? = null,
    /** Suggestions the user skipped. */
    val skipped: Set<Long> = emptySet(),
)

data class PlanUiState(
    val date: LocalDate,
    val today: LocalDate,
    val plan: DayPlan,
    val strategy: SchedulingStrategy,
    val useWorkHours: Boolean,
    val breaks: Boolean,
    val timeFormat: TimeFormat,
    val skippedCount: Int,
    val applying: Boolean,
)

sealed interface PlanEvent {
    data class Applied(val count: Int, val previous: List<DueChange>) : PlanEvent
}

@HiltViewModel
class PlanViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val tasks: TaskRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val date = MutableStateFlow(
        maxOf(savedState.toRoute<PlanRoute>().epochDay?.let(LocalDate::ofEpochDay) ?: time.today(), time.today()),
    )
    private val options = MutableStateFlow(PlanOptions())
    private val applying = MutableStateFlow(false)
    private val clockTick = MutableStateFlow(0)

    private val _events = Channel<PlanEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val state: StateFlow<PlanUiState?> = combine(
        combine(tasks.observeTasks(), preferences.preferences, ::Pair),
        date,
        options,
        applying,
        clockTick,
    ) { (all, prefs), date, options, applying, _ ->
        val now = time.zonedNow().toLocalDateTime()
        val strategy = options.strategy ?: prefs.schedulingStrategy
        val useWorkHours = options.useWorkHours ?: DayPlanner.defaultUseWorkHours(date)
        val breaks = options.breaks ?: prefs.breaksEnabled
        val candidates = all.filter { it.id !in options.skipped }
        PlanUiState(
            date = date,
            today = now.toLocalDate(),
            plan = DayPlanner.plan(candidates, date, now, PlanSettings(prefs.dayRhythm, strategy, breaks, useWorkHours)),
            strategy = strategy,
            useWorkHours = useWorkHours,
            breaks = breaks,
            timeFormat = prefs.timeFormat,
            skippedCount = options.skipped.size,
            applying = applying,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setDate(value: LocalDate) {
        date.value = maxOf(value, time.today())
        options.update { it.copy(skipped = emptySet()) }
    }

    fun setStrategy(value: SchedulingStrategy) = options.update { it.copy(strategy = value) }
    fun setUseWorkHours(value: Boolean) = options.update { it.copy(useWorkHours = value) }
    fun setBreaks(value: Boolean) = options.update { it.copy(breaks = value) }
    fun skip(taskId: Long) = options.update { it.copy(skipped = it.skipped + taskId) }
    fun restoreSkipped() = options.update { it.copy(skipped = emptySet()) }
    fun refreshClock() = clockTick.update { it + 1 }

    /** Gives every suggested task its time, all in one transaction. */
    fun apply() {
        val current = state.value ?: return
        val suggested = current.plan.suggested
        if (suggested.isEmpty() || applying.value) return
        applying.value = true
        viewModelScope.launch {
            try {
                val defaultReminder = preferences.preferences.first().defaultReminderMinutes
                val previous = tasks.applyDueChanges(
                    suggested.map { block ->
                        DueChange(
                            taskId = block.task.id,
                            date = block.start.toLocalDate(),
                            time = block.start.toLocalTime(),
                            // Keep the task's own reminder; otherwise use the user's default.
                            reminderMinutesBefore = block.task.reminderMinutesBefore ?: defaultReminder,
                        )
                    },
                )
                _events.send(PlanEvent.Applied(suggested.size, previous))
            } finally {
                applying.value = false
            }
        }
    }

    fun undo(previous: List<DueChange>) {
        viewModelScope.launch { tasks.applyDueChanges(previous) }
    }
}
