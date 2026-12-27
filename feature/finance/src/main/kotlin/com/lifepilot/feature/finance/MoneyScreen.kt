package com.lifepilot.feature.finance

import com.lifepilot.core.designsystem.util.MoneyFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.Money
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.finance.SpendingInsight
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun MoneyScreen(
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onAddEntry: (income: Boolean, epochDay: Long?) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSavings: () -> Unit,
    viewModel: MoneyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val expenseNames = stringArrayResource(R.array.feature_finance_default_expense).toList()
    val incomeNames = stringArrayResource(R.array.feature_finance_default_income).toList()
    MoneyContent(
        state = state,
        onBack = onBack,
        onStart = { viewModel.start(it, expenseNames, incomeNames) },
        onChangeCurrency = viewModel::changeCurrency,
        onShowMonth = viewModel::showMonth,
        onOpenEntry = onOpenEntry,
        onAddEntry = onAddEntry,
        onOpenCategories = onOpenCategories,
        onOpenSavings = onOpenSavings,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyContent(
    state: MoneyUiState,
    onBack: () -> Unit,
    onStart: (String) -> Unit,
    onChangeCurrency: (String) -> Unit,
    onShowMonth: (YearMonth) -> Unit,
    onOpenEntry: (Long) -> Unit,
    onAddEntry: (income: Boolean, epochDay: Long?) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSavings: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var currencyDialog by rememberSaveable { mutableStateOf(false) }
    val ready = state as? MoneyUiState.Ready
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_finance_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_finance_title)) },
                actions = {
                    if (ready != null) {
                        IconButton(onClick = onOpenSavings, modifier = Modifier.testTag("money_open_savings")) {
                            Icon(Icons.Outlined.Savings, contentDescription = stringResource(R.string.feature_finance_savings))
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("money_menu")) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_finance_more))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_finance_categories)) },
                                    onClick = { menuOpen = false; onOpenCategories() },
                                    modifier = Modifier.testTag("money_open_categories"),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_finance_currency)) },
                                    onClick = { menuOpen = false; currencyDialog = true },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (ready != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        val day = if (ready.isCurrentMonth) null else ready.month.atEndOfMonth().toEpochDay()
                        onAddEntry(false, day)
                    },
                    icon = { Icon(Icons.Outlined.Add, null) },
                    text = { Text(stringResource(R.string.feature_finance_add)) },
                    modifier = Modifier.testTag("money_add"),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when (state) {
                MoneyUiState.Loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                MoneyUiState.NeedsCurrency -> CurrencySetup(onStart)
                is MoneyUiState.Ready -> Overview(state, onShowMonth, onOpenEntry)
            }
        }
    }

    if (currencyDialog && ready != null) {
        CurrencyDialog(
            current = ready.currency,
            onDismiss = { currencyDialog = false },
            onPick = { currencyDialog = false; onChangeCurrency(it) },
        )
    }
}

@Composable
private fun CurrencySetup(onStart: (String) -> Unit) {
    val locale = currentLocale()
    val context = LocalContext.current
    val choices = remember(locale) { currencyChoices(locale, phoneCountry(context)) }
    var picked by rememberSaveable { mutableStateOf(choices.first()) }
    // The list scrolls; "Start" stays at the bottom where it can always be reached.
    Column(
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(LpSpacing.l),
    ) {
        Text(stringResource(R.string.feature_finance_setup_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.feature_finance_setup_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            choices.forEach { code -> CurrencyRow(code, code == picked, locale) { picked = code } }
        }
        Button(onClick = { onStart(picked) }, modifier = Modifier.fillMaxWidth().testTag("money_start")) {
            Text(stringResource(R.string.feature_finance_setup_start))
        }
    }
}

@Composable
private fun CurrencyRow(code: String, selected: Boolean, locale: java.util.Locale, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("currency_$code"),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text("$code · ${currencyName(code, locale)}", Modifier.padding(start = LpSpacing.m))
    }
}

/** Only currencies with the same number of decimals, so saved amounts keep their meaning. */
@Composable
private fun CurrencyDialog(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val locale = currentLocale()
    val choices = remember(locale, current) {
        (listOf(current) + currencyChoices(locale)).distinct().filter { Money.decimals(it) == Money.decimals(current) }
    }
    var picked by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_finance_currency)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.feature_finance_currency_note), style = MaterialTheme.typography.bodySmall)
                choices.forEach { code -> CurrencyRow(code, code == picked, locale) { picked = code } }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(picked) }) { Text(stringResource(R.string.feature_finance_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_finance_cancel)) } },
    )
}

@Composable
private fun Overview(state: MoneyUiState.Ready, onShowMonth: (YearMonth) -> Unit, onOpenEntry: (Long) -> Unit) {
    val locale = currentLocale()
    val money = remember(state.currency, locale) { MoneyFormat(state.currency, locale) }
    val report = state.report
    val byDate = remember(state.entries) { state.entries.groupBy { it.date } }
    LazyColumn(
        contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("money_list"),
    ) {
        item { MonthSwitcher(state, onShowMonth) }
        item { Summary(report.expense, report.income, report.balance, money) }
        items(report.insights) { InsightCard(it, state, money) }
        if (report.expense > 0) {
            item { LpSectionHeader(stringResource(R.string.feature_finance_by_day)) }
            item {
                DailySpendingChart(
                    daily = report.dailyExpense,
                    month = report.month,
                    today = if (state.isCurrentMonth) state.today.dayOfMonth else null,
                    money = money,
                )
            }
            item { LpSectionHeader(stringResource(R.string.feature_finance_by_category)) }
            item { CategoryBars(report.byCategory, report.expense, money) }
        }
        if (state.budgets.isNotEmpty()) {
            item { LpSectionHeader(stringResource(R.string.feature_finance_budgets)) }
            items(state.budgets, key = { "budget_${it.id}" }) { category ->
                BudgetRow(category, report.byCategory.firstOrNull { it.category?.id == category.id }?.amount ?: 0, money)
            }
        }
        if (state.entries.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = LpSpacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.feature_finance_empty_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.feature_finance_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item { LpSectionHeader(stringResource(R.string.feature_finance_entries)) }
            byDate.forEach { (date, list) ->
                item(key = "day_${date.toEpochDay()}") {
                    Text(
                        formatLongDate(date, locale),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = LpSpacing.s),
                    )
                }
                items(list, key = { "entry_${it.id}" }) { entry ->
                    EntryRow(entry, state.categories[entry.categoryId ?: -1], money) { onOpenEntry(entry.id) }
                }
            }
        }
    }
}

@Composable
private fun MonthSwitcher(state: MoneyUiState.Ready, onShowMonth: (YearMonth) -> Unit) {
    val locale = currentLocale()
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = { onShowMonth(state.month.minusMonths(1)) }, modifier = Modifier.testTag("money_prev_month")) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = stringResource(R.string.feature_finance_prev_month))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(monthTitle(state.month, locale), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("money_month"))
            if (!state.isCurrentMonth) {
                Text(
                    stringResource(R.string.feature_finance_this_month),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onShowMonth(YearMonth.from(state.today)) }.padding(LpSpacing.xs),
                )
            }
        }
        IconButton(
            onClick = { onShowMonth(state.month.plusMonths(1)) },
            enabled = !state.isCurrentMonth,
            modifier = Modifier.testTag("money_next_month"),
        ) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = stringResource(R.string.feature_finance_next_month))
        }
    }
}

@Composable
private fun Summary(spent: Long, income: Long, balance: Long, money: MoneyFormat) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            Column {
                Text(stringResource(R.string.feature_finance_spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money.format(spent), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("money_spent"))
            }
            HorizontalDivider()
            Row {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_finance_income), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(money.format(income), style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("money_income"))
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_finance_left), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (balance < 0) "\u2212" + money.format(-balance) else money.format(balance),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (balance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("money_left"),
                    )
                }
            }
        }
    }
}

@Composable
private fun InsightCard(insight: SpendingInsight, state: MoneyUiState.Ready, money: MoneyFormat) {
    val locale = currentLocale()
    val noCategory = stringResource(R.string.feature_finance_no_category)
    val (icon: ImageVector, text: String, serious: Boolean) = when (insight) {
        is SpendingInsight.OverBudget -> Triple(
            Icons.Outlined.ErrorOutline,
            stringResource(R.string.feature_finance_insight_over, insight.category.name, money.format(insight.spent), money.format(insight.budget)),
            true,
        )
        is SpendingInsight.NearBudget -> Triple(
            Icons.Outlined.WarningAmber,
            stringResource(R.string.feature_finance_insight_near, insight.category.name, money.format(insight.spent), money.format(insight.budget)),
            false,
        )
        is SpendingInsight.AboveUsual -> Triple(
            Icons.AutoMirrored.Outlined.TrendingUp,
            stringResource(R.string.feature_finance_insight_above, insight.category?.name ?: noCategory, money.format(insight.spent), money.format(insight.usual)),
            false,
        )
        is SpendingInsight.LargeExpense -> Triple(
            Icons.Outlined.Info,
            stringResource(
                R.string.feature_finance_insight_large,
                money.format(insight.entry.amount),
                insight.entry.date.format(DateTimeFormatter.ofPattern("d MMM", locale)),
                insight.category?.name ?: noCategory,
                money.format(insight.typical),
            ),
            false,
        )
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (serious) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("money_insight"),
    ) {
        Row(Modifier.padding(LpSpacing.m), horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            Icon(
                icon,
                null,
                tint = if (serious) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (serious) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun BudgetRow(category: MoneyCategory, spent: Long, money: MoneyFormat) {
    val budget = category.monthlyBudget ?: return
    val over = spent > budget
    Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs), modifier = Modifier.padding(vertical = LpSpacing.xs).testTag("money_budget_${category.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(category.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.feature_finance_budget_of, money.format(spent), money.format(budget)),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        LinearProgressIndicator(
            progress = { (spent.toFloat() / budget).coerceIn(0f, 1f) },
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
            drawStopIndicator = {},
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
            if (over) Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
            Text(
                if (over) {
                    stringResource(R.string.feature_finance_budget_over, money.format(spent - budget))
                } else {
                    stringResource(R.string.feature_finance_budget_left, money.format(budget - spent))
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EntryRow(entry: MoneyEntry, category: MoneyCategory?, money: MoneyFormat, onClick: () -> Unit) {
    val title = category?.name ?: stringResource(R.string.feature_finance_no_category)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("money_entry_${entry.id}"),
    ) {
        Row(Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.m), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (entry.note.isNotEmpty()) {
                    Text(
                        entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val income = entry.type == EntryType.INCOME
            Text(
                money.signed(if (income) entry.amount else -entry.amount),
                style = MaterialTheme.typography.titleSmall,
                color = if (income) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
