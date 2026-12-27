package com.lifepilot.feature.analytics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.analytics.AnalyticsReporter
import com.lifepilot.domain.analytics.PeriodReport
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AnalyticsUiState(
    val report: PeriodReport,
    /** 0 is the current week or month, -1 the one before, and so on. */
    val offset: Int,
    val prefs: UserPreferences,
)

/** Only reads data, apart from the weekly summary switch. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val reporter: AnalyticsReporter,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
    private val saved: SavedStateHandle,
) : ViewModel() {

    private val period = saved.getStateFlow(KEY_PERIOD, ReportPeriod.WEEK.name)
    private val offset = saved.getStateFlow(KEY_OFFSET, 0)

    val state: StateFlow<AnalyticsUiState?> = combine(period, offset) { p, o -> p to o }
        .flatMapLatest { (p, o) ->
            combine(reporter.observe(ReportPeriod.valueOf(p), o, time.zonedNow()), preferences.preferences) { report, prefs ->
                AnalyticsUiState(report, o, prefs)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPeriod(value: ReportPeriod) {
        if (value.name == period.value) return
        saved[KEY_PERIOD] = value.name
        saved[KEY_OFFSET] = 0
    }

    fun previous() {
        saved[KEY_OFFSET] = offset.value - 1
    }

    /** Never past the current period: there is nothing to show in the future. */
    fun next() {
        if (offset.value < 0) saved[KEY_OFFSET] = offset.value + 1
    }

    fun setWeeklyReport(on: Boolean) {
        viewModelScope.launch { preferences.update { it.copy(weeklyReport = on) } }
    }

    private companion object {
        const val KEY_PERIOD = "period"
        const val KEY_OFFSET = "offset"
    }
}
