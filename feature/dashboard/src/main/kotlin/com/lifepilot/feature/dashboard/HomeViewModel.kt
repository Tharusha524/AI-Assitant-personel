package com.lifepilot.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.DailySummary
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.HomeSection
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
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
)

sealed interface HomeEvent {
    data class Completed(val result: CompletionResult, val title: String) : HomeEvent
    data class Added(val title: String) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val taskRepository: TaskRepository,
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
    ) { prefs, tasks, _ ->
        val now = timeSource.zonedNow()
        HomeUiState(
            greeting = greetingFor(now.toLocalTime()),
            today = now.toLocalDate(),
            now = now.toLocalTime(),
            summary = DailySummary.from(tasks, now.toLocalDate(), now.toLocalTime(), timeSource.zone()),
            rhythm = prefs.dayRhythm,
            timeFormat = prefs.timeFormat,
            hiddenSections = prefs.hiddenHomeSections,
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

    fun setSectionVisible(section: HomeSection, visible: Boolean) {
        viewModelScope.launch {
            preferencesRepository.update {
                it.copy(hiddenHomeSections = if (visible) it.hiddenHomeSections - section else it.hiddenHomeSections + section)
            }
        }
    }
}
