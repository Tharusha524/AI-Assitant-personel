package com.lifepilot.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CategoriesUiState(val currency: String, val expense: List<MoneyCategory>, val income: List<MoneyCategory>)

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val repository: MoneyRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {

    val state: StateFlow<CategoriesUiState?> = combine(repository.observeCategories(), preferences.preferences) { all, prefs ->
        CategoriesUiState(
            currency = prefs.currencyCode ?: "USD",
            expense = all.filter { it.type == EntryType.EXPENSE },
            income = all.filter { it.type == EntryType.INCOME },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(name: String, type: EntryType, budget: Long?) {
        viewModelScope.launch { repository.addCategory(name, type, budget.takeIf { type == EntryType.EXPENSE }) }
    }

    fun update(category: MoneyCategory, name: String, budget: Long?) {
        viewModelScope.launch { repository.updateCategory(category.id, name, budget.takeIf { category.type == EntryType.EXPENSE }) }
    }

    fun delete(category: MoneyCategory) {
        viewModelScope.launch { repository.deleteCategory(category.id) }
    }
}
