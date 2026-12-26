package com.lifepilot.feature.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.CalendarEntry
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.byDueDate
import com.lifepilot.domain.model.calendarEntries
import com.lifepilot.domain.repository.CompletionResult
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

enum class CalendarMode { DAY, WEEK, MONTH, AGENDA }

data class CalendarUiState(
    val mode: CalendarMode,
    val selected: LocalDate,
    val today: LocalDate,
    val now: LocalTime,
    val firstDayOfWeek: DayOfWeek,
    val timeFormat: TimeFormat,
    val rhythm: DayRhythm,
    /** The days on screen, both ends included. */
    val from: LocalDate,
    val to: LocalDate,
    val entries: List<CalendarEntry>,
    /** Open tasks due before today; shown at the top of the agenda. */
    val overdue: List<Task>,
) {
    val byDay: Map<LocalDate, List<CalendarEntry>> by lazy { entries.groupBy { it.date } }
}

sealed interface CalendarEvent {
    data class Completed(val result: CompletionResult, val title: String) : CalendarEvent
}

/** The visible days for a mode. Pure, so it is unit-tested. */
internal fun visibleRange(mode: CalendarMode, selected: LocalDate, today: LocalDate, firstDay: DayOfWeek): Pair<LocalDate, LocalDate> =
    when (mode) {
        CalendarMode.DAY -> selected to selected
        CalendarMode.WEEK -> weekStart(selected, firstDay).let { it to it.plusDays(6) }
        // Six full weeks, so every month fits and the grid never changes height.
        CalendarMode.MONTH -> weekStart(selected.withDayOfMonth(1), firstDay).let { it to it.plusDays(MONTH_GRID_DAYS - 1L) }
        CalendarMode.AGENDA -> today to today.plusDays(AGENDA_DAYS)
    }

internal fun weekStart(date: LocalDate, firstDay: DayOfWeek): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(firstDay))

internal fun step(mode: CalendarMode, date: LocalDate, forward: Boolean): LocalDate {
    val n = if (forward) 1L else -1L
    return when (mode) {
        CalendarMode.DAY -> date.plusDays(n)
        CalendarMode.WEEK -> date.plusWeeks(n)
        CalendarMode.MONTH -> date.plusMonths(n)
        CalendarMode.AGENDA -> date
    }
}

internal const val MONTH_GRID_DAYS = 42
internal const val AGENDA_DAYS = 60L

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val tasks: TaskRepository,
    preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val mode = MutableStateFlow(
        CalendarMode.entries.firstOrNull { it.name == savedState.get<String>(KEY_MODE) } ?: CalendarMode.MONTH,
    )
    private val selected = MutableStateFlow(savedState.get<Long>(KEY_SELECTED)?.let(LocalDate::ofEpochDay) ?: time.today())

    /** Bumped when the screen comes back, so "today" and the time line stay current. */
    private val clockTick = MutableStateFlow(0)

    private val _events = Channel<CalendarEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val state: StateFlow<CalendarUiState?> = combine(
        tasks.observeTasks(),
        preferences.preferences,
        mode,
        selected,
        clockTick,
    ) { all, prefs, mode, selected, _ ->
        val now = time.zonedNow()
        val today = now.toLocalDate()
        val (from, to) = visibleRange(mode, selected, today, prefs.firstDayOfWeek)
        CalendarUiState(
            mode = mode,
            selected = selected,
            today = today,
            now = now.toLocalTime(),
            firstDayOfWeek = prefs.firstDayOfWeek,
            timeFormat = prefs.timeFormat,
            rhythm = prefs.dayRhythm,
            from = from,
            to = to,
            entries = all.calendarEntries(from, to, today),
            overdue = if (mode == CalendarMode.AGENDA) {
                all.filter { task -> task.isOpen && task.dueDate.let { it != null && it < today } }.sortedWith(byDueDate)
            } else {
                emptyList()
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setMode(value: CalendarMode) {
        mode.value = value
        savedState[KEY_MODE] = value.name
    }

    fun select(date: LocalDate) {
        selected.value = date
        savedState[KEY_SELECTED] = date.toEpochDay()
    }

    /** Opens one day in the day view (from a month cell or a week header). */
    fun openDay(date: LocalDate) {
        select(date)
        setMode(CalendarMode.DAY)
    }

    fun previous() = select(step(mode.value, selected.value, forward = false))
    fun next() = select(step(mode.value, selected.value, forward = true))
    fun goToToday() = select(time.today())
    fun refreshClock() = clockTick.update { it + 1 }

    fun toggleDone(task: Task) {
        viewModelScope.launch {
            if (task.status == TaskStatus.COMPLETED) {
                tasks.reopen(task.id)
            } else {
                tasks.complete(task.id)?.let { _events.send(CalendarEvent.Completed(it, task.title)) }
            }
        }
    }

    fun undoComplete(result: CompletionResult) {
        viewModelScope.launch { tasks.undoComplete(result) }
    }

    private companion object {
        const val KEY_MODE = "calendar_mode"
        const val KEY_SELECTED = "calendar_selected"
    }
}
