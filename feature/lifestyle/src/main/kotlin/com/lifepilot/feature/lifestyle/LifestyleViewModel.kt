package com.lifepilot.feature.lifestyle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.lifestyle.ExerciseKind
import com.lifepilot.domain.lifestyle.ExerciseSession
import com.lifepilot.domain.lifestyle.InvalidMedicationException
import com.lifepilot.domain.lifestyle.LifestyleRepository
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.lifestyle.LifestyleStats
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDraft
import com.lifepilot.domain.lifestyle.MedicationError
import com.lifepilot.domain.lifestyle.SleepLog
import com.lifepilot.domain.lifestyle.WaterDrink
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class LifestyleUiState(
    val today: LocalDate,
    val prefs: UserPreferences,
    val drinksToday: List<WaterDrink>,
    val weekExercise: List<ExerciseSession>,
    /** The last 7 nights, newest first. */
    val sleep: List<SleepLog>,
    val medications: List<Medication>,
    /** Today's taken doses: medicine id and time. */
    val takenToday: Set<Pair<Long, LocalTime>>,
) {
    val settings: LifestyleSettings get() = prefs.lifestyle
    val waterToday: Int get() = drinksToday.sumOf { it.amountMl }
    val weekMinutes: Int get() = weekExercise.sumOf { it.minutes }
    val lastNight: SleepLog? get() = sleep.firstOrNull { it.date == today }
    val averageSleep: Int? get() = LifestyleStats.averageSleepMinutes(today.minusDays(6), sleep)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LifestyleViewModel @Inject constructor(
    private val repository: LifestyleRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val today = time.today()

    private val dayData = combine(
        repository.observeWater(today, today),
        repository.observeSleep(today.minusDays(6), today),
        repository.observeMedications(),
        repository.observeDoses(today, today),
    ) { water, sleep, meds, doses -> DayData(water, sleep, meds, doses.map { it.medicationId to it.time }.toSet()) }

    // The week depends on the first day of the week setting.
    private val week = preferences.preferences.map { it.firstDayOfWeek }.distinctUntilChanged().flatMapLatest { firstDay ->
        val range = LifestyleStats.weekOf(today, firstDay)
        repository.observeExercise(range.start, range.endInclusive)
    }

    val state: StateFlow<LifestyleUiState?> = combine(preferences.preferences, dayData, week) { prefs, day, sessions ->
        LifestyleUiState(today, prefs, day.water, sessions, day.sleep, day.meds, day.taken)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addGlass() = launch {
        repository.addWater(preferences.preferences.first().lifestyle.glassMl, today)
    }

    /** Takes back today's last drink. */
    fun undoGlass() = launch { state.value?.drinksToday?.lastOrNull()?.let { repository.deleteWater(it.id) } }

    fun updateSettings(transform: (LifestyleSettings) -> LifestyleSettings) = launch {
        preferences.update { it.copy(lifestyle = transform(it.lifestyle)) }
    }

    fun logExercise(kind: ExerciseKind, minutes: Int, note: String) = launch { repository.addExercise(kind, minutes, note, today) }

    fun deleteExercise(id: Long) = launch { repository.deleteExercise(id) }

    /** Last night: filed under today, the morning woken up. */
    fun saveSleep(bedtime: LocalTime, wakeTime: LocalTime) = launch { repository.saveSleep(today, bedtime, wakeTime) }

    fun deleteSleep(id: Long) = launch { repository.deleteSleep(id) }

    fun toggleDose(medicationId: Long, time: LocalTime) = launch {
        if (state.value?.takenToday?.contains(medicationId to time) == true) {
            repository.unmarkTaken(medicationId, today, time)
        } else {
            repository.markTaken(medicationId, today, time)
        }
    }

    /** Saves a medicine ([id] 0 adds one). Returns the problems instead when it cannot. */
    suspend fun saveMedication(id: Long, draft: MedicationDraft): List<MedicationError> {
        val errors = draft.normalized().validate()
        if (errors.isNotEmpty()) return errors
        return try {
            if (id == 0L) repository.addMedication(draft) else repository.updateMedication(id, draft)
            emptyList()
        } catch (e: InvalidMedicationException) {
            e.errors
        }
    }

    fun deleteMedication(id: Long) = launch { repository.deleteMedication(id) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private data class DayData(
        val water: List<WaterDrink>,
        val sleep: List<SleepLog>,
        val meds: List<Medication>,
        val taken: Set<Pair<Long, LocalTime>>,
    )
}
