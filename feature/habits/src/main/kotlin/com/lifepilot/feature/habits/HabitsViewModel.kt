package com.lifepilot.feature.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class HabitItem(val habit: Habit, val stats: HabitStats)

data class HabitsUiState(
    val today: LocalDate,
    val firstDayOfWeek: DayOfWeek,
    val active: List<HabitItem>,
    val archived: List<HabitItem>,
) {
    /** The last seven days, oldest first, for the check-in strip. */
    val recentDays: List<LocalDate> get() = (6 downTo 0).map { today.minusDays(it.toLong()) }
}

internal fun habitItem(habit: Habit, today: LocalDate, firstDay: DayOfWeek, zone: ZoneId) =
    HabitItem(habit, HabitStats.of(habit, today, habit.createdAt.atZone(zone).toLocalDate(), firstDay))

@HiltViewModel
class HabitsViewModel @Inject constructor(
    private val habits: HabitRepository,
    preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    // Bumped when the screen comes back, so "today" is right after midnight.
    private val clockTick = MutableStateFlow(0)

    val state: StateFlow<HabitsUiState?> = combine(habits.observeHabits(), preferences.preferences, clockTick) { all, prefs, _ ->
        val today = time.today()
        val items = all.map { habitItem(it, today, prefs.firstDayOfWeek, time.zone()) }
        HabitsUiState(
            today = today,
            firstDayOfWeek = prefs.firstDayOfWeek,
            // Still to do today first, then the rest; each in the order they were made.
            active = items.filterNot { it.habit.archived }.sortedBy { it.stats.doneToday || !it.stats.scheduledToday },
            archived = items.filter { it.habit.archived },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshClock() = clockTick.update { it + 1 }

    /** Days in the future cannot be checked. */
    fun setDone(habit: Habit, date: LocalDate, done: Boolean) {
        if (date > time.today()) return
        viewModelScope.launch { habits.setDone(habit.id, date, done) }
    }
}
