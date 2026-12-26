package com.lifepilot.feature.habits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitDraft
import com.lifepilot.domain.model.HabitDraftError
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.model.InvalidHabitException
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.habits.navigation.HabitEditorRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject

/** The editor's working copy; plain data so it survives rotation and process death. */
@Serializable
data class HabitEditorDraft(
    val title: String = "",
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    /** ISO day numbers, 1 = Monday. */
    val days: List<Int> = emptyList(),
    val timesPerWeek: Int = 3,
    val reminderMinute: Int? = null,
) {
    val reminderTime: LocalTime? get() = reminderMinute?.let(::minuteOfDayToLocalTime)

    fun toHabitDraft() = HabitDraft(
        title = title,
        schedule = HabitSchedule(frequency, days.map(DayOfWeek::of).toSet(), timesPerWeek),
        reminderTime = reminderTime,
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): HabitEditorDraft? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        fun from(habit: Habit) = HabitEditorDraft(
            title = habit.title,
            frequency = habit.schedule.frequency,
            days = habit.schedule.days.map { it.value }.sorted(),
            timesPerWeek = habit.schedule.timesPerWeek,
            reminderMinute = habit.reminderTime?.toMinuteOfDay(),
        )
    }
}

data class HabitEditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val missing: Boolean = false,
    val archived: Boolean = false,
    val draft: HabitEditorDraft = HabitEditorDraft(),
    val original: HabitEditorDraft = HabitEditorDraft(),
    val errors: List<HabitDraftError> = emptyList(),
    val saving: Boolean = false,
) {
    val hasChanges: Boolean get() = draft != original
}

@HiltViewModel
class HabitEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: HabitRepository,
    preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val habitId = savedState.toRoute<HabitEditorRoute>().habitId

    private val _state = MutableStateFlow(HabitEditorUiState(isNew = habitId == 0L))
    val state: StateFlow<HabitEditorUiState> = _state.asStateFlow()

    val timeFormat: StateFlow<TimeFormat> = preferences.preferences.map { it.timeFormat }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TimeFormat.SYSTEM)

    /** Streaks and rate for an existing habit, as saved (not the unsaved edits). */
    val stats: StateFlow<HabitStats?> = (if (habitId == 0L) flowOf(null) else repository.observeHabit(habitId))
        .combine(preferences.preferences) { habit, prefs ->
            habit?.let { HabitStats.of(it, time.today(), it.createdAt.atZone(time.zone()).toLocalDate(), prefs.firstDayOfWeek) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val habit = if (habitId == 0L) null else repository.observeHabit(habitId).first()
        if (habitId != 0L && habit == null) {
            _state.update { it.copy(loading = false, missing = true) }
            return
        }
        val restored = savedState.get<String>(KEY_DRAFT)?.let(HabitEditorDraft::decode)
        val restoredOriginal = savedState.get<String>(KEY_ORIGINAL)?.let(HabitEditorDraft::decode)
        val original = restoredOriginal ?: habit?.let(HabitEditorDraft::from) ?: HabitEditorDraft()
        val draft = restored ?: original
        savedState[KEY_ORIGINAL] = original.encode()
        savedState[KEY_DRAFT] = draft.encode()
        _state.update { it.copy(loading = false, draft = draft, original = original, archived = habit?.archived == true) }
    }

    fun edit(transform: (HabitEditorDraft) -> HabitEditorDraft) {
        _state.update { current ->
            val next = transform(current.draft)
            savedState[KEY_DRAFT] = next.encode()
            current.copy(draft = next, errors = if (current.errors.isEmpty()) emptyList() else validate(next))
        }
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        val errors = validate(current.draft)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val draft = current.draft.toHabitDraft()
                if (current.isNew) repository.create(draft) else repository.update(habitId, draft)
                close()
            } catch (e: InvalidHabitException) {
                _state.update { it.copy(saving = false, errors = e.errors) }
            }
        }
    }

    fun setArchived(archived: Boolean) {
        if (habitId == 0L) return
        viewModelScope.launch {
            repository.setArchived(habitId, archived)
            close()
        }
    }

    fun delete() {
        if (habitId == 0L) return
        viewModelScope.launch {
            repository.delete(habitId)
            close()
        }
    }

    private suspend fun close() {
        savedState.remove<String>(KEY_DRAFT)
        savedState.remove<String>(KEY_ORIGINAL)
        _state.update { it.copy(saving = false, original = it.draft) }
        _closed.send(Unit)
    }

    private fun validate(draft: HabitEditorDraft) = draft.toHabitDraft().normalized().validate()

    private companion object {
        const val KEY_DRAFT = "habit_editor_draft"
        const val KEY_ORIGINAL = "habit_editor_original"
    }
}
