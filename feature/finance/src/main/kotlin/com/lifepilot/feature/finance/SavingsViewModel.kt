package com.lifepilot.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.finance.MoneyRepository
import com.lifepilot.domain.finance.SavingsGoal
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SavingsUiState(val currency: String, val today: LocalDate, val goals: List<SavingsGoal>)

@HiltViewModel
class SavingsViewModel @Inject constructor(
    private val repository: MoneyRepository,
    preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    val state: StateFlow<SavingsUiState?> = combine(repository.observeSavingsGoals(), preferences.preferences) { goals, prefs ->
        // Goals still being saved for first, then reached ones.
        SavingsUiState(prefs.currencyCode ?: "USD", time.today(), goals.sortedBy { it.reached })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(name: String, target: Long, deadline: LocalDate?) {
        viewModelScope.launch { repository.addSavingsGoal(name, target, deadline) }
    }

    fun update(goal: SavingsGoal, name: String, target: Long, deadline: LocalDate?) {
        viewModelScope.launch { repository.updateSavingsGoal(goal.id, name, target, deadline) }
    }

    fun delete(goal: SavingsGoal) {
        viewModelScope.launch { repository.deleteSavingsGoal(goal.id) }
    }

    /** [amount] is positive; [takeOut] turns it into a withdrawal. */
    fun move(goal: SavingsGoal, amount: Long, takeOut: Boolean) {
        viewModelScope.launch { repository.addDeposit(goal.id, if (takeOut) -amount else amount, time.today()) }
    }
}
