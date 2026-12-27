package com.lifepilot.feature.finance

import com.lifepilot.core.designsystem.util.MoneyFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.Money
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyLimits

@Composable
fun CategoriesScreen(onBack: () -> Unit, viewModel: CategoriesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CategoriesContent(state, onBack, viewModel::add, viewModel::update, viewModel::delete)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesContent(
    state: CategoriesUiState?,
    onBack: () -> Unit,
    onAdd: (String, EntryType, Long?) -> Unit,
    onUpdate: (MoneyCategory, String, Long?) -> Unit,
    onDelete: (MoneyCategory) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_finance_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_finance_categories)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_finance_new_category)) },
                modifier = Modifier.testTag("money_category_add"),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state == null) {
                CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                return@Box
            }
            val money = MoneyFormat(state.currency, currentLocale())
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            ) {
                item { LpSectionHeader(stringResource(R.string.feature_finance_expense_categories)) }
                items(state.expense, key = { it.id }) { CategoryRow(it, money) { editingId = it.id } }
                item { LpSectionHeader(stringResource(R.string.feature_finance_income_categories)) }
                items(state.income, key = { it.id }) { CategoryRow(it, money) { editingId = it.id } }
            }

            if (adding) {
                CategoryDialog(null, state.currency, onDismiss = { adding = false }, onSave = { name, type, budget ->
                    adding = false
                    onAdd(name, type, budget)
                }, onDelete = null)
            }
            val editing = editingId?.let { id -> (state.expense + state.income).firstOrNull { it.id == id } }
            if (editing != null) {
                CategoryDialog(
                    editing,
                    state.currency,
                    onDismiss = { editingId = null },
                    onSave = { name, _, budget ->
                        editingId = null
                        onUpdate(editing, name, budget)
                    },
                    onDelete = {
                        editingId = null
                        onDelete(editing)
                    },
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(category: MoneyCategory, money: MoneyFormat, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("money_category_row_${category.id}"),
    ) {
        Column(Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.m)) {
            Text(category.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (category.type == EntryType.EXPENSE) {
                Text(
                    category.monthlyBudget?.let { stringResource(R.string.feature_finance_budget_per_month, money.format(it)) }
                        ?: stringResource(R.string.feature_finance_no_budget),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Adds a category ([existing] null) or edits one. Income categories have no budget. */
@Composable
private fun CategoryDialog(
    existing: MoneyCategory?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (String, EntryType, Long?) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: EntryType.EXPENSE) }
    var budgetText by rememberSaveable { mutableStateOf(existing?.monthlyBudget?.let { Money.toInput(it, currency) } ?: "") }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val nameError = name.isBlank()
    val budget = Money.parse(budgetText, currency)
    val budgetError = budgetText.isNotBlank() && budget == null
    val locale = currentLocale()
    val symbol = remember(currency, locale) { MoneyFormat(currency, locale).symbol }

    if (confirmDelete && existing != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_finance_delete_category, existing.name)) },
            text = { Text(stringResource(R.string.feature_finance_delete_category_body)) },
            confirmButton = {
                TextButton(onClick = onDelete, modifier = Modifier.testTag("money_category_delete_confirm")) {
                    Text(stringResource(R.string.feature_finance_delete))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_finance_cancel)) } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.feature_finance_new_category else R.string.feature_finance_edit_category)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                if (existing == null) {
                    LpSegmentedChoice(
                        options = listOf(EntryType.EXPENSE, EntryType.INCOME),
                        selected = type,
                        onSelect = { type = it },
                        modifier = Modifier.fillMaxWidth(),
                    ) { stringResource(if (it == EntryType.INCOME) R.string.feature_finance_income else R.string.feature_finance_expense) }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MoneyLimits.MAX_NAME) },
                    label = { Text(stringResource(R.string.feature_finance_name)) },
                    singleLine = true,
                    isError = showErrors && nameError,
                    supportingText = if (showErrors && nameError) { { Text(stringResource(R.string.feature_finance_error_name)) } } else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().testTag("money_category_name"),
                )
                if (type == EntryType.EXPENSE) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { t -> budgetText = t.filter { it.isDigit() || it == '.' || it == ',' }.take(20) },
                        label = { Text(stringResource(R.string.feature_finance_monthly_budget)) },
                        prefix = { Text("$symbol ") },
                        singleLine = true,
                        isError = showErrors && budgetError,
                        supportingText = if (showErrors && budgetError) { { Text(stringResource(R.string.feature_finance_error_budget)) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("money_category_budget"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (nameError || budgetError) showErrors = true else onSave(name, type, budget)
                },
                modifier = Modifier.testTag("money_category_save"),
            ) { Text(stringResource(R.string.feature_finance_save)) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("money_category_delete")) {
                        Text(stringResource(R.string.feature_finance_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_finance_cancel)) }
            }
        },
    )
}
