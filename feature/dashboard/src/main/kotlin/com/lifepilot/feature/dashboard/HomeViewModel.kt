package com.lifepilot.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    val rhythm: DayRhythm,
    val timeFormat: TimeFormat,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    repository: UserPreferencesRepository,
    private val timeSource: TimeSource,
) : ViewModel() {

    // Bumped when the screen returns to the foreground, so the greeting and date stay current
    // without a timer running in the background.
    private val clockTick = MutableStateFlow(0)

    val uiState: StateFlow<HomeUiState?> = combine(repository.preferences, clockTick) { prefs, _ ->
        val now = timeSource.zonedNow()
        HomeUiState(
            greeting = greetingFor(now.toLocalTime()),
            today = now.toLocalDate(),
            rhythm = prefs.dayRhythm,
            timeFormat = prefs.timeFormat,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshClock() {
        clockTick.value++
    }
}
