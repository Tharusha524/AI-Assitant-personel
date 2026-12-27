package com.lifepilot.feature.finance

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.InvalidMoneyEntryException
import com.lifepilot.domain.finance.Money
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntryDraft
import com.lifepilot.domain.finance.MoneyEntryError
import com.lifepilot.domain.finance.MoneyRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.feature.finance.navigation.MoneyEntryRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** What the user is typing; plain data so it survives rotation and process death. */
@Serializable
data class EntryForm(
    val income: Boolean = false,
    val amountText: String = "",
    val categoryId: Long? = null,
    val note: String = "",
    val epochDay: Long,
) {
    val type: EntryType get() = if (income) EntryType.INCOME else EntryType.EXPENSE

    fun toDraft(currency: String) = MoneyEntryDraft(
        type = type,
        amount = Money.parse(amountText, currency) ?: 0,
        categoryId = categoryId,
        note = note,
        date = LocalDate.ofEpochDay(epochDay),
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(text: String): EntryForm? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
    }
}

data class EntryEditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val missing: Boolean = false,
    val currency: String = "",
    val form: EntryForm = EntryForm(epochDay = 0),
    val original: EntryForm = EntryForm(epochDay = 0),
    val errors: List<MoneyEntryError> = emptyList(),
    val saving: Boolean = false,
) {
    val hasChanges: Boolean get() = form != original
}

@HiltViewModel
class EntryEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: MoneyRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : ViewModel() {

    private val route = savedState.toRoute<MoneyEntryRoute>()

    private val _state = MutableStateFlow(EntryEditorUiState(isNew = route.entryId == 0L))
    val state: StateFlow<EntryEditorUiState> = _state.asStateFlow()

    val categories: StateFlow<List<MoneyCategory>> =
        repository.observeCategories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _closed = Channel<Unit>(Channel.CONFLATED)
    val closed = _closed.receiveAsFlow()

    val today: LocalDate get() = time.today()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val currency = preferences.preferences.first().currencyCode
            ?: runCatching { java.util.Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("USD")
        val restored = savedState.get<String>(KEY_FORM)?.let(EntryForm::decode)
        val restoredOriginal = savedState.get<String>(KEY_ORIGINAL)?.let(EntryForm::decode)
        if (restored != null && restoredOriginal != null) {
            _state.update { it.copy(loading = false, currency = currency, form = restored, original = restoredOriginal) }
            return
        }
        val original = if (route.entryId == 0L) {
            EntryForm(income = route.income, epochDay = route.epochDay ?: time.today().toEpochDay())
        } else {
            val entry = repository.observeEntry(route.entryId).first()
            if (entry == null) {
                _state.update { it.copy(loading = false, missing = true, currency = currency) }
                return
            }
            EntryForm(
                income = entry.type == EntryType.INCOME,
                amountText = Money.toInput(entry.amount, currency),
                categoryId = entry.categoryId,
                note = entry.note,
                epochDay = entry.date.toEpochDay(),
            )
        }
        savedState[KEY_ORIGINAL] = original.encode()
        savedState[KEY_FORM] = original.encode()
        _state.update { it.copy(loading = false, currency = currency, form = original, original = original) }
    }

    fun edit(transform: (EntryForm) -> EntryForm) {
        _state.update { current ->
            var next = transform(current.form)
            // A category belongs to one type; switching type drops it.
            if (next.income != current.form.income) next = next.copy(categoryId = null)
            savedState[KEY_FORM] = next.encode()
            current.copy(form = next, errors = if (current.errors.isEmpty()) emptyList() else validate(next, current.currency))
        }
    }

    fun save() {
        val current = _state.value
        if (current.saving || current.loading || current.missing) return
        val errors = validate(current.form, current.currency)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(errors = errors) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val draft = current.form.toDraft(current.currency)
                if (current.isNew) repository.addEntry(draft) else repository.updateEntry(route.entryId, draft)
                finish()
            } catch (e: InvalidMoneyEntryException) {
                _state.update { it.copy(saving = false, errors = e.errors) }
            }
        }
    }

    fun delete() {
        if (route.entryId == 0L) return
        viewModelScope.launch {
            repository.deleteEntry(route.entryId)
            finish()
        }
    }

    private suspend fun finish() {
        savedState.remove<String>(KEY_FORM)
        savedState.remove<String>(KEY_ORIGINAL)
        _state.update { it.copy(saving = false, original = it.form) }
        _closed.send(Unit)
    }

    private fun validate(form: EntryForm, currency: String): List<MoneyEntryError> {
        val draft = form.toDraft(currency).normalized()
        val errors = draft.validate().toMutableList()
        // parse() refuses amounts over the limit; say "too large" instead of "no amount" then.
        if (Money.isTooLarge(form.amountText, currency)) {
            errors.remove(MoneyEntryError.NO_AMOUNT)
            errors.add(MoneyEntryError.TOO_LARGE)
        }
        return errors.distinct()
    }

    private companion object {
        const val KEY_FORM = "money_entry_form"
        const val KEY_ORIGINAL = "money_entry_original"
    }
}
