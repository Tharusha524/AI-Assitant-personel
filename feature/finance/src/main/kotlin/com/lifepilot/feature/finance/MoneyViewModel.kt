package com.lifepilot.feature.finance

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.finance.MoneyRepository
import com.lifepilot.domain.finance.MonthReport
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

sealed interface MoneyUiState {
    data object Loading : MoneyUiState

    /** No currency chosen yet: the first-time setup shows. */
    data object NeedsCurrency : MoneyUiState

    data class Ready(
        val currency: String,
        val today: LocalDate,
        val report: MonthReport,
        /** This month's entries, newest first. */
        val entries: List<MoneyEntry>,
        val categories: Map<Long, MoneyCategory>,
    ) : MoneyUiState {
        val month: YearMonth get() = report.month
        val isCurrentMonth: Boolean get() = month == YearMonth.from(today)
        val budgets get() = categories.values.filter { (it.monthlyBudget ?: 0) > 0 }.sortedBy { it.position }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MoneyViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: MoneyRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val month = savedState.getStateFlow(KEY_MONTH, YearMonth.from(time.today()).toString())

    val state: StateFlow<MoneyUiState> = preferences.preferences.map { it.currencyCode }.distinctUntilChanged()
        .flatMapLatest { currency ->
            if (currency == null) {
                flowOf(MoneyUiState.NeedsCurrency)
            } else {
                month.flatMapLatest { text ->
                    val m = YearMonth.parse(text)
                    val today = time.today()
                    // The report compares with earlier months, so read those too.
                    val from = minOf(m.minusMonths(MonthReport.HISTORY_MONTHS.toLong()).atDay(1), m.atDay(1).minusDays(90))
                    combine(repository.observeEntries(from, m.atEndOfMonth()), repository.observeCategories()) { entries, categories ->
                        MoneyUiState.Ready(
                            currency = currency,
                            today = today,
                            report = MonthReport.from(m, entries, categories, today),
                            entries = entries.filter { YearMonth.from(it.date) == m },
                            categories = categories.associateBy { it.id },
                        )
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyUiState.Loading)

    fun showMonth(m: YearMonth) {
        // No months in the future: nothing to show there yet.
        savedState[KEY_MONTH] = minOf(m, YearMonth.from(time.today())).toString()
    }

    /** First-time setup: the currency, and starting categories named in the UI's language. */
    fun start(currency: String, expenseNames: List<String>, incomeNames: List<String>) {
        viewModelScope.launch {
            repository.addDefaultCategoriesIfNone(expenseNames, incomeNames)
            preferences.update { it.copy(currencyCode = currency) }
        }
    }

    fun changeCurrency(currency: String) {
        viewModelScope.launch { preferences.update { it.copy(currencyCode = currency) } }
    }

    private companion object {
        const val KEY_MONTH = "money_month"
    }
}
