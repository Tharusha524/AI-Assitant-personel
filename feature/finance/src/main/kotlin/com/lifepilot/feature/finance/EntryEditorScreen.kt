package com.lifepilot.feature.finance

import com.lifepilot.core.designsystem.util.MoneyFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntryError
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun EntryEditorScreen(onClose: () -> Unit, viewModel: EntryEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onClose() } }
    EntryEditorContent(
        state = state,
        categories = categories,
        today = viewModel.today,
        onEdit = viewModel::edit,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onClose = onClose,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntryEditorContent(
    state: EntryEditorUiState,
    categories: List<MoneyCategory>,
    today: LocalDate,
    onEdit: ((EntryForm) -> EntryForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    val tryClose = { if (state.hasChanges) showDiscard = true else onClose() }
    BackHandler(enabled = state.hasChanges) { showDiscard = true }
    val form = state.form
    val errors = state.errors
    val locale = currentLocale()
    val amountFocus = remember { FocusRequester() }
    LaunchedEffect(state.loading) {
        if (!state.loading && state.isNew) runCatching { amountFocus.requestFocus() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = tryClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_finance_close))
                    }
                },
                title = {
                    Text(
                        stringResource(
                            when {
                                !state.isNew -> R.string.feature_finance_edit_entry
                                form.income -> R.string.feature_finance_new_income
                                else -> R.string.feature_finance_new_expense
                            },
                        ),
                    )
                },
                actions = {
                    if (!state.isNew && !state.missing) {
                        IconButton(onClick = { showDelete = true }, modifier = Modifier.testTag("money_entry_delete")) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.feature_finance_delete))
                        }
                    }
                    TextButton(
                        onClick = onSave,
                        enabled = !state.loading && !state.saving && !state.missing,
                        modifier = Modifier.testTag("money_entry_save"),
                    ) { Text(stringResource(R.string.feature_finance_save)) }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.missing -> Text(stringResource(R.string.feature_finance_missing), Modifier.padding(LpSpacing.xl))
                else -> Column(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
                ) {
                    LpSegmentedChoice(
                        options = listOf(false, true),
                        selected = form.income,
                        onSelect = { income -> onEdit { it.copy(income = income) } },
                        modifier = Modifier.fillMaxWidth().testTag("money_entry_type"),
                    ) { income -> stringResource(if (income) R.string.feature_finance_income else R.string.feature_finance_expense) }

                    val money = remember(state.currency, locale) { MoneyFormat(state.currency, locale) }
                    OutlinedTextField(
                        value = form.amountText,
                        onValueChange = { text -> onEdit { it.copy(amountText = text.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(20)) } },
                        label = { Text(stringResource(R.string.feature_finance_amount)) },
                        prefix = { Text(money.symbol + " ") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        isError = MoneyEntryError.NO_AMOUNT in errors || MoneyEntryError.TOO_LARGE in errors,
                        supportingText = when {
                            MoneyEntryError.TOO_LARGE in errors -> { { Text(stringResource(R.string.feature_finance_error_too_large)) } }
                            MoneyEntryError.NO_AMOUNT in errors -> { { Text(stringResource(R.string.feature_finance_error_amount)) } }
                            else -> null
                        },
                        modifier = Modifier.fillMaxWidth().focusRequester(amountFocus).testTag("money_entry_amount"),
                    )

                    Text(stringResource(R.string.feature_finance_category), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                        categories.filter { it.type == form.type }.forEach { category ->
                            FilterChip(
                                selected = form.categoryId == category.id,
                                onClick = { onEdit { it.copy(categoryId = if (it.categoryId == category.id) null else category.id) } },
                                label = { Text(category.name) },
                                modifier = Modifier.testTag("money_entry_category_${category.id}"),
                            )
                        }
                    }

                    Text(stringResource(R.string.feature_finance_date), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    val date = LocalDate.ofEpochDay(form.epochDay)
                    AssistChip(
                        onClick = { pickDate = true },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                        label = { Text(if (date == today) stringResource(R.string.feature_finance_today) else formatLongDate(date, locale)) },
                        modifier = Modifier.testTag("money_entry_date"),
                    )

                    OutlinedTextField(
                        value = form.note,
                        onValueChange = { text -> onEdit { it.copy(note = text) } },
                        label = { Text(stringResource(R.string.feature_finance_note)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        isError = MoneyEntryError.NOTE_TOO_LONG in errors,
                        supportingText = if (MoneyEntryError.NOTE_TOO_LONG in errors) {
                            { Text(stringResource(R.string.feature_finance_error_note)) }
                        } else {
                            null
                        },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("money_entry_note"),
                    )
                    Box(Modifier.padding(bottom = LpSpacing.xxl))
                }
            }
        }
    }

    if (pickDate) {
        val todayMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(form.epochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            // Money already spent or received: no future dates.
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        onEdit { it.copy(epochDay = day) }
                    }
                    pickDate = false
                }) { Text(stringResource(R.string.feature_finance_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.feature_finance_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(R.string.feature_finance_delete_entry)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; onDelete() }, modifier = Modifier.testTag("money_entry_delete_confirm")) {
                    Text(stringResource(R.string.feature_finance_delete))
                }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.feature_finance_cancel)) } },
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.feature_finance_discard_title)) },
            confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.feature_finance_discard)) } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.feature_finance_keep_editing)) } },
        )
    }
}

