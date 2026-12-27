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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.domain.finance.Money
import com.lifepilot.domain.finance.MoneyLimits
import com.lifepilot.domain.finance.SavingsGoal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun SavingsScreen(onBack: () -> Unit, viewModel: SavingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SavingsContent(state, onBack, viewModel::add, viewModel::update, viewModel::delete, viewModel::move)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsContent(
    state: SavingsUiState?,
    onBack: () -> Unit,
    onAdd: (String, Long, LocalDate?) -> Unit,
    onUpdate: (SavingsGoal, String, Long, LocalDate?) -> Unit,
    onDelete: (SavingsGoal) -> Unit,
    onMove: (SavingsGoal, Long, Boolean) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Goal id, and whether money goes out.
    var moving by rememberSaveable { mutableStateOf<Pair<Long, Boolean>?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_finance_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_finance_savings)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_finance_new_goal)) },
                modifier = Modifier.testTag("savings_add"),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state == null) {
                CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                return@Box
            }
            val locale = currentLocale()
            val money = remember(state.currency, locale) { MoneyFormat(state.currency, locale) }
            if (state.goals.isEmpty()) {
                LpEmptyState(
                    icon = Icons.Outlined.Savings,
                    title = stringResource(R.string.feature_finance_savings_empty_title),
                    message = stringResource(R.string.feature_finance_savings_empty_body),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, top = LpSpacing.s, bottom = 96.dp),
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                ) {
                    items(state.goals, key = { it.id }) { goal ->
                        GoalCard(
                            goal,
                            money,
                            onPutIn = { moving = goal.id to false },
                            onTakeOut = { moving = goal.id to true },
                            onEdit = { editingId = goal.id },
                            onDelete = { deletingId = goal.id },
                        )
                    }
                }
            }

            if (adding) {
                GoalDialog(null, state.currency, state.today, onDismiss = { adding = false }) { name, target, deadline ->
                    adding = false
                    onAdd(name, target, deadline)
                }
            }
            state.goals.firstOrNull { it.id == editingId }?.let { goal ->
                GoalDialog(goal, state.currency, state.today, onDismiss = { editingId = null }) { name, target, deadline ->
                    editingId = null
                    onUpdate(goal, name, target, deadline)
                }
            }
            state.goals.firstOrNull { it.id == deletingId }?.let { goal ->
                AlertDialog(
                    onDismissRequest = { deletingId = null },
                    title = { Text(stringResource(R.string.feature_finance_delete_goal, goal.name)) },
                    text = { Text(stringResource(R.string.feature_finance_delete_goal_body)) },
                    confirmButton = {
                        TextButton(onClick = { deletingId = null; onDelete(goal) }, modifier = Modifier.testTag("savings_delete_confirm")) {
                            Text(stringResource(R.string.feature_finance_delete))
                        }
                    },
                    dismissButton = { TextButton(onClick = { deletingId = null }) { Text(stringResource(R.string.feature_finance_cancel)) } },
                )
            }
            moving?.let { (id, takeOut) ->
                state.goals.firstOrNull { it.id == id }?.let { goal ->
                    MoveDialog(goal, takeOut, money, onDismiss = { moving = null }) { amount ->
                        moving = null
                        onMove(goal, amount, takeOut)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalCard(
    goal: SavingsGoal,
    money: MoneyFormat,
    onPutIn: () -> Unit,
    onTakeOut: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val locale = currentLocale()
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("savings_goal_${goal.id}"),
    ) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(goal.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${(goal.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_finance_more))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.feature_finance_edit)) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_finance_delete)) },
                            onClick = { menu = false; onDelete() },
                            modifier = Modifier.testTag("savings_delete"),
                        )
                    }
                }
            }
            LinearProgressIndicator(progress = { goal.progress }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
            Text(
                stringResource(R.string.feature_finance_saved_of, money.format(goal.saved), money.format(goal.target)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("savings_saved_${goal.id}"),
            )
            if (goal.reached) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.feature_finance_goal_reached), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            } else {
                goal.deadline?.let {
                    Text(
                        stringResource(R.string.feature_finance_goal_by, formatLongDate(it, locale)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                FilledTonalButton(onClick = onPutIn, modifier = Modifier.testTag("savings_put_in_${goal.id}")) {
                    Text(stringResource(R.string.feature_finance_put_in))
                }
                if (goal.saved > 0) {
                    OutlinedButton(onClick = onTakeOut, modifier = Modifier.testTag("savings_take_out_${goal.id}")) {
                        Text(stringResource(R.string.feature_finance_take_out))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalDialog(
    existing: SavingsGoal?,
    currency: String,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (String, Long, LocalDate?) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var targetText by rememberSaveable { mutableStateOf(existing?.target?.let { Money.toInput(it, currency) } ?: "") }
    var deadlineDay by rememberSaveable { mutableStateOf(existing?.deadline?.toEpochDay()) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    val locale = currentLocale()
    val symbol = remember(currency, locale) { MoneyFormat(currency, locale).symbol }
    val target = Money.parse(targetText, currency)

    if (pickDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (deadlineDay?.let(LocalDate::ofEpochDay) ?: today.plusMonths(3)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { deadlineDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pickDate = false
                }) { Text(stringResource(R.string.feature_finance_ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.feature_finance_cancel)) } },
        ) { DatePicker(state = pickerState) }
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.feature_finance_new_goal else R.string.feature_finance_edit_goal)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MoneyLimits.MAX_NAME) },
                    label = { Text(stringResource(R.string.feature_finance_goal_name)) },
                    singleLine = true,
                    isError = showErrors && name.isBlank(),
                    supportingText = if (showErrors && name.isBlank()) { { Text(stringResource(R.string.feature_finance_error_name)) } } else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("savings_name"),
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { t -> targetText = t.filter { it.isDigit() || it == '.' || it == ',' }.take(20) },
                    label = { Text(stringResource(R.string.feature_finance_target)) },
                    prefix = { Text("$symbol ") },
                    singleLine = true,
                    isError = showErrors && target == null,
                    supportingText = if (showErrors && target == null) { { Text(stringResource(R.string.feature_finance_error_amount)) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("savings_target"),
                )
                Text(stringResource(R.string.feature_finance_deadline), style = MaterialTheme.typography.labelLarge)
                val day = deadlineDay
                if (day == null) {
                    AssistChip(
                        onClick = { pickDate = true },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
                        label = { Text(stringResource(R.string.feature_finance_pick_date)) },
                    )
                } else {
                    InputChip(
                        selected = true,
                        onClick = { pickDate = true },
                        label = { Text(formatLongDate(LocalDate.ofEpochDay(day), locale)) },
                        trailingIcon = {
                            IconButton(onClick = { deadlineDay = null }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_finance_clear_date))
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank() || target == null) showErrors = true else onSave(name, target, deadlineDay?.let(LocalDate::ofEpochDay))
                },
                modifier = Modifier.testTag("savings_save"),
            ) { Text(stringResource(R.string.feature_finance_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_finance_cancel)) } },
    )
}

/** Adds money to a goal, or takes some out (never more than is saved). */
@Composable
private fun MoveDialog(goal: SavingsGoal, takeOut: Boolean, money: MoneyFormat, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    val amount = Money.parse(text, money.currencyCode)
    val tooMuch = takeOut && amount != null && amount > goal.saved
    val error = when {
        amount == null -> stringResource(R.string.feature_finance_error_amount)
        tooMuch -> stringResource(R.string.feature_finance_error_take_out, money.format(goal.saved))
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (takeOut) R.string.feature_finance_take_out else R.string.feature_finance_put_in)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Text(goal.name, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { t -> text = t.filter { it.isDigit() || it == '.' || it == ',' }.take(20) },
                    label = { Text(stringResource(R.string.feature_finance_amount)) },
                    prefix = { Text(money.symbol + " ") },
                    singleLine = true,
                    isError = showErrors && error != null,
                    supportingText = if (showErrors && error != null) { { Text(error) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("savings_amount"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (error != null || amount == null) showErrors = true else onConfirm(amount) },
                modifier = Modifier.testTag("savings_amount_save"),
            ) { Text(stringResource(R.string.feature_finance_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_finance_cancel)) } },
    )
}
