package com.lifepilot.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.DailySummary
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalProgress
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.model.HomeSection
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.CompletionResult
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.NoteRepository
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
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

enum class Greeting { MORNING, AFTERNOON, EVENING, NIGHT }

internal fun greetingFor(time: LocalTime): Greeting = when (time.hour) {
    in 5..11 -> Greeting.MORNING
    in 12..16 -> Greeting.AFTERNOON
    in 17..21 -> Greeting.EVENING
    else -> Greeting.NIGHT
}

data class HomeUiState(
    val greeting: Greeting,
    val today: LocalDate,
    val now: LocalTime,
    val summary: DailySummary,
    val rhythm: DayRhythm,
    val timeFormat: TimeFormat,
    val hiddenSections: Set<HomeSection>,
    /** Habits still wanted today (done ones stay, ticked). */
    val habits: List<HomeHabit> = emptyList(),
    /** True when the user has no habits at all, to show a "start one" hint. */
    val noHabits: Boolean = true,
    /** Active goals, soonest target first. */
    val goals: List<HomeGoal> = emptyList(),
)

data class HomeHabit(val id: Long, val title: String, val doneToday: Boolean, val streak: Int)

data class HomeGoal(val id: Long, val title: String, val progress: Float, val daysLeft: Long?)

sealed interface HomeEvent {
    data class Completed(val result: CompletionResult, val title: String) : HomeEvent
    data class Added(val title: String) : HomeEvent
    data class NoteSaved(val noteId: Long) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val taskRepository: TaskRepository,
    private val habitRepository: HabitRepository,
    goalRepository: GoalRepository,
    private val noteRepository: NoteRepository,
    private val timeSource: TimeSource,
) : ViewModel() {

    // Bumped when the screen returns to the foreground, so the greeting, date and overdue state
    // stay current without a timer running in the background.
    private val clockTick = MutableStateFlow(0)

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val uiState: StateFlow<HomeUiState?> = combine(
        preferencesRepository.preferences,
        taskRepository.observeTasks(),
        clockTick,
        habitRepository.observeHabits(),
        goalRepository.observeGoals(),
    ) { prefs, tasks, _, habits, goals ->
        val now = timeSource.zonedNow()
        val today = now.toLocalDate()
        val activeHabits = habits.filterNot { it.archived }
        HomeUiState(
            greeting = greetingFor(now.toLocalTime()),
            today = now.toLocalDate(),
            now = now.toLocalTime(),
            summary = DailySummary.from(tasks, now.toLocalDate(), now.toLocalTime(), timeSource.zone()),
            rhythm = prefs.dayRhythm,
            timeFormat = prefs.timeFormat,
            hiddenSections = prefs.hiddenHomeSections,
            habits = activeHabits
                .filter { it.schedule.isScheduledOn(today) }
                .map { habit ->
                    val stats = HabitStats.of(habit, today, habit.createdAt.atZone(timeSource.zone()).toLocalDate(), prefs.firstDayOfWeek)
                    HomeHabit(habit.id, habit.title, stats.doneToday, stats.currentStreak)
                }
                .sortedBy { it.doneToday },
            noHabits = activeHabits.isEmpty(),
            goals = goals.filter { it.isActive }
                .sortedWith(compareBy<Goal, LocalDate?>(nullsLast()) { it.targetDate }.thenBy { it.createdAt })
                .map { HomeGoal(it.id, it.title, GoalProgress.of(it, tasks).fraction, it.daysLeft(today)) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshClock() = clockTick.update { it + 1 }

    /** Quick capture: a title is enough; the task is due today. */
    fun quickAdd(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            taskRepository.create(TaskDraft(title = clean.take(TaskDraft.MAX_TITLE), dueDate = timeSource.today()))
            _events.send(HomeEvent.Added(clean))
        }
    }

    /** Quick capture: the text becomes a note right away; the first line shows as its title. */
    fun quickNote(text: String) {
        val clean = text.trim().take(NoteDraft.MAX_BODY)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = noteRepository.create(NoteDraft(body = clean))
            _events.send(HomeEvent.NoteSaved(id))
        }
    }

    fun toggleDone(task: Task) {
        viewModelScope.launch {
            if (task.status == TaskStatus.COMPLETED) {
                taskRepository.reopen(task.id)
            } else {
                taskRepository.complete(task.id)?.let { _events.send(HomeEvent.Completed(it, task.title)) }
            }
        }
    }

    fun undoComplete(result: CompletionResult) {
        viewModelScope.launch { taskRepository.undoComplete(result) }
    }

    fun setHabitDone(habitId: Long, done: Boolean) {
        viewModelScope.launch { habitRepository.setDone(habitId, timeSource.today(), done) }
    }

    fun setSectionVisible(section: HomeSection, visible: Boolean) {
        viewModelScope.launch {
            preferencesRepository.update {
                it.copy(hiddenHomeSections = if (visible) it.hiddenHomeSections - section else it.hiddenHomeSections + section)
            }
        }
    }
}
