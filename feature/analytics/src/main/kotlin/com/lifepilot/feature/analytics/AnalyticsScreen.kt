package com.lifepilot.feature.analytics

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpBarRow
import com.lifepilot.core.designsystem.component.LpColumnChart
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.MoneyFormat
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.analytics.PeriodReport
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.analytics.WeeklyReport
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** What the screen can do; one object so the content stays testable without a ViewModel. */
data class AnalyticsActions(
    val onPeriod: (ReportPeriod) -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onWeeklyReport: (Boolean) -> Unit = {},
)

@Composable
fun AnalyticsScreen(onBack: () -> Unit, viewModel: AnalyticsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AnalyticsContent(
        state = state,
        onBack = onBack,
        actions = AnalyticsActions(
            onPeriod = viewModel::setPeriod,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onWeeklyReport = viewModel::setWeeklyReport,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsContent(state: AnalyticsUiState?, onBack: () -> Unit, actions: AnalyticsActions) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_analytics_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_analytics_title)) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state == null) {
                CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                return@Box
            }
            val report = state.report
            val locale = currentLocale()
            val money = remember(state.prefs.currencyCode, locale) { state.prefs.currencyCode?.let { MoneyFormat(it, locale) } }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
                contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, top = LpSpacing.s, bottom = LpSpacing.xxl),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("analytics_list"),
            ) {
                item {
                    LpSegmentedChoice(
                        options = ReportPeriod.entries,
                        selected = report.period,
                        onSelect = actions.onPeriod,
                        modifier = Modifier.testTag("analytics_period"),
                    ) {
                        stringResource(if (it == ReportPeriod.WEEK) R.string.feature_analytics_week else R.string.feature_analytics_month)
                    }
                }
                item { PeriodSwitcher(report, state.offset, locale, actions) }
                if (report.isEmpty) {
                    item { EmptyCard() }
                } else {
                    item { HighlightsCard(report, money, locale) }
                    item { TasksCard(report, locale) }
                    item { HabitsCard(report) }
                    item { FocusCard(report, locale) }
                    if (report.money != null && money != null) item { MoneyCard(report, money) }
                    if (report.health.hasData) item { HealthCard(report) }
                }
                item { WeeklyReportRow(state, locale, actions.onWeeklyReport) }
            }
        }
    }
}

@Composable
private fun PeriodSwitcher(report: PeriodReport, offset: Int, locale: Locale, actions: AnalyticsActions) {
    val title = when {
        report.period == ReportPeriod.WEEK && offset == 0 -> stringResource(R.string.feature_analytics_this_week)
        report.period == ReportPeriod.WEEK && offset == -1 -> stringResource(R.string.feature_analytics_last_week)
        report.period == ReportPeriod.MONTH && offset == 0 -> stringResource(R.string.feature_analytics_this_month)
        report.period == ReportPeriod.MONTH && offset == -1 -> stringResource(R.string.feature_analytics_last_month)
        else -> null
    }
    val dates = rangeText(report, locale)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = actions.onPrevious, modifier = Modifier.testTag("analytics_previous")) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = stringResource(R.string.feature_analytics_previous))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title ?: dates, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("analytics_period_title"))
            if (title != null) Text(dates, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = actions.onNext, enabled = offset < 0, modifier = Modifier.testTag("analytics_next")) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(R.string.feature_analytics_next))
        }
    }
}

private fun rangeText(report: PeriodReport, locale: Locale): String = when (report.period) {
    ReportPeriod.MONTH -> report.range.start.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
    ReportPeriod.WEEK -> {
        val f = DateTimeFormatter.ofPattern("d MMM", locale)
        "${report.range.start.format(f)} – ${report.range.end.format(f)}"
    }
}

@Composable
private fun EmptyCard() {
    Section(Icons.Outlined.Insights, stringResource(R.string.feature_analytics_empty), "analytics_empty") {
        Text(stringResource(R.string.feature_analytics_empty_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HighlightsCard(report: PeriodReport, money: MoneyFormat?, locale: Locale) {
    val lines = report.highlights().mapNotNull { highlightText(it, money, locale) }.take(MAX_HIGHLIGHTS)
    if (lines.isEmpty()) return
    Section(Icons.Outlined.AutoAwesome, stringResource(R.string.feature_analytics_glance), "analytics_highlights") {
        lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            stringResource(
                when {
                    report.isCurrent && report.period == ReportPeriod.WEEK -> R.string.feature_analytics_compared_current_week
                    report.isCurrent -> R.string.feature_analytics_compared_current_month
                    report.period == ReportPeriod.WEEK -> R.string.feature_analytics_compared_past_week
                    else -> R.string.feature_analytics_compared_past_month
                },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val MAX_HIGHLIGHTS = 6

@Composable
private fun beforeText(report: PeriodReport, value: String): String = stringResource(
    when {
        report.isCurrent && report.period == ReportPeriod.WEEK -> R.string.feature_analytics_before_current_week
        report.isCurrent -> R.string.feature_analytics_before_current_month
        report.period == ReportPeriod.WEEK -> R.string.feature_analytics_before_past_week
        else -> R.string.feature_analytics_before_past_month
    },
    value,
)

@Composable
private fun TasksCard(report: PeriodReport, locale: Locale) {
    val t = report.tasks
    Section(Icons.Outlined.TaskAlt, stringResource(R.string.feature_analytics_tasks), "analytics_tasks") {
        BigNumber(pluralStringResource(R.plurals.feature_analytics_tasks_done, t.completed, t.completed), "analytics_tasks_total")
        Caption(beforeText(report, t.completedBefore.toString()))
        val countText: @Composable (Long) -> String = { pluralStringResource(R.plurals.feature_analytics_tasks_count, it.toInt(), it.toInt()) }
        DayChart(
            report = report,
            values = t.perDay.map { it.toLong() },
            valueText = countText,
            description = stringResource(R.string.feature_analytics_tasks_by_day),
            tag = "analytics_tasks_chart",
            locale = locale,
        )
        t.onTimePercent?.let { Line(stringResource(R.string.feature_analytics_on_time, it)) }
        if (t.overdue > 0) Line(stringResource(R.string.feature_analytics_overdue, t.overdue))
        if (t.postponed > 0) Line(stringResource(R.string.feature_analytics_postponed, t.postponed))
        val categories = t.byCategory.take(TOP_ITEMS)
        if (categories.size > 1 || categories.singleOrNull()?.category != null) {
            SubTitle(stringResource(R.string.feature_analytics_by_category))
            val max = categories.maxOf { it.count }
            val noCategory = stringResource(R.string.feature_analytics_no_category)
            categories.forEach { c ->
                LpBarRow(c.category?.name ?: noCategory, c.count.toString(), c.count.toFloat() / max)
            }
        }
    }
}

private const val TOP_ITEMS = 3

@Composable
private fun HabitsCard(report: PeriodReport) {
    val h = report.habits
    Section(Icons.Outlined.Repeat, stringResource(R.string.feature_analytics_habits), "analytics_habits") {
        val percent = h.percent
        if (percent == null) {
            Caption(stringResource(R.string.feature_analytics_habits_none))
            return@Section
        }
        BigNumber(stringResource(R.string.feature_analytics_habits_rate, percent), "analytics_habits_total")
        h.percentBefore?.let { Caption(beforeText(report, "$it%")) }
        h.items.forEach { item ->
            val whole = item.expected == Math.floor(item.expected)
            LpBarRow(
                label = item.title,
                value = "${item.percent}%",
                fraction = item.percent / 100f,
                caption = if (whole) {
                    stringResource(R.string.feature_analytics_habit_days, item.done, item.expected.toInt())
                } else {
                    stringResource(R.string.feature_analytics_habit_times, item.done)
                },
                track = true,
                modifier = Modifier.testTag("analytics_habit_${item.habitId}"),
            )
        }
    }
}

@Composable
private fun FocusCard(report: PeriodReport, locale: Locale) {
    val f = report.focus
    Section(Icons.Outlined.Timer, stringResource(R.string.feature_analytics_focus), "analytics_focus") {
        if (f.minutes == 0L && f.minutesBefore == 0L) {
            Caption(stringResource(R.string.feature_analytics_focus_none))
            return@Section
        }
        BigNumber(duration(f.minutes), "analytics_focus_total")
        Caption(pluralStringResource(R.plurals.feature_analytics_sessions, f.sessions, f.sessions) + " · " + beforeText(report, duration(f.minutesBefore)))
        DayChart(
            report = report,
            values = f.perDay,
            valueText = { duration(it) },
            description = stringResource(R.string.feature_analytics_focus_by_day),
            tag = "analytics_focus_chart",
            locale = locale,
        )
        if (f.topTasks.isNotEmpty()) {
            SubTitle(stringResource(R.string.feature_analytics_top_tasks))
            f.topTasks.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(duration(t.minutes), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun MoneyCard(report: PeriodReport, money: MoneyFormat) {
    val m = report.money ?: return
    Section(Icons.Outlined.AccountBalanceWallet, stringResource(R.string.feature_analytics_money), "analytics_money") {
        BigNumber(stringResource(R.string.feature_analytics_spent, money.format(m.spent)), "analytics_money_total")
        Caption(beforeText(report, money.format(m.spentBefore)))
        if (m.income > 0) Line(stringResource(R.string.feature_analytics_income, money.format(m.income)))
        val top = m.byCategory.take(TOP_ITEMS)
        if (top.isNotEmpty()) {
            SubTitle(stringResource(R.string.feature_analytics_top_spending))
            val max = top.maxOf { it.amount }.coerceAtLeast(1)
            val noCategory = stringResource(R.string.feature_analytics_no_category)
            top.forEach { c -> LpBarRow(c.category?.name ?: noCategory, money.format(c.amount), c.amount.toFloat() / max) }
        }
    }
}

@Composable
private fun HealthCard(report: PeriodReport) {
    val h = report.health
    Section(Icons.Outlined.FavoriteBorder, stringResource(R.string.feature_analytics_health), "analytics_health") {
        if (h.waterAverageMl > 0) {
            Line(stringResource(R.string.feature_analytics_water, h.waterAverageMl, h.waterGoalMl))
            Caption(stringResource(R.string.feature_analytics_water_days, h.waterGoalDays, report.countedDays))
        }
        if (h.exerciseMinutes > 0) Line(stringResource(R.string.feature_analytics_exercise, h.exerciseMinutes, h.exerciseTarget))
        h.sleepAverageMinutes?.let { Line(stringResource(R.string.feature_analytics_sleep, duration(it.toLong()), h.sleepNights)) }
        if (h.dosesDue > 0) Line(stringResource(R.string.feature_analytics_medicine, h.dosesTaken, h.dosesDue))
    }
}

@Composable
private fun WeeklyReportRow(state: AnalyticsUiState, locale: Locale, onChange: (Boolean) -> Unit) {
    val on = state.prefs.weeklyReport
    val lastDay = state.prefs.firstDayOfWeek.minus(1).getDisplayName(TextStyle.FULL, locale)
    val time = formatTime(WeeklyReport.TIME, state.prefs.timeFormat.is24Hour(), locale)
    val notificationsOn = NotificationManagerCompat.from(LocalContext.current).areNotificationsEnabled()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = { onChange(!on) },
        modifier = Modifier.fillMaxWidth().testTag("analytics_weekly_report").semantics { role = Role.Switch },
    ) {
        Row(Modifier.padding(LpSpacing.l), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                Text(stringResource(R.string.feature_analytics_weekly_report), style = MaterialTheme.typography.titleSmall)
                Caption(stringResource(R.string.feature_analytics_weekly_report_text, lastDay, time))
                if (on && !notificationsOn) {
                    Text(stringResource(R.string.feature_analytics_notifications_off), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Switch(checked = on, onCheckedChange = null, modifier = Modifier.padding(start = LpSpacing.m))
        }
    }
}

/** Columns per day of the period; days after today stay empty. */
@Composable
private fun DayChart(
    report: PeriodReport,
    values: List<Long>,
    valueText: @Composable (Long) -> String,
    description: String,
    tag: String,
    locale: Locale,
) {
    val dayFormat = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    val texts = values.map { valueText(it) }
    val todayIndex = if (report.isCurrent) report.range.dates().indexOf(report.today) else null
    LpColumnChart(
        values = values,
        maxLabel = texts.getOrNull(values.indices.maxByOrNull { values[it] } ?: 0).orEmpty(),
        hint = stringResource(R.string.feature_analytics_tap_hint),
        selectedLabel = { i -> stringResource(R.string.feature_analytics_day_value, report.range.start.plusDays(i.toLong()).format(dayFormat), texts[i]) },
        axisLabel = { i ->
            val date = report.range.start.plusDays(i.toLong())
            if (report.period == ReportPeriod.WEEK) date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) else date.dayOfMonth.toString()
        },
        description = description,
        markIndex = todayIndex,
        chartTag = tag,
        selectedTag = "${tag}_selected",
        resetKey = report.range,
    )
}

@Composable
internal fun duration(minutes: Long): String {
    val h = (minutes / 60).toInt()
    val m = (minutes % 60).toInt()
    return when {
        h == 0 -> stringResource(R.string.feature_analytics_minutes, m)
        m == 0 -> stringResource(R.string.feature_analytics_hours, h)
        else -> stringResource(R.string.feature_analytics_hours_minutes, h, m)
    }
}

@Composable
private fun Section(icon: ImageVector, title: String, tag: String, content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = LpSpacing.s))
            }
            content()
        }
    }
}

@Composable
private fun BigNumber(text: String, tag: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag(tag))
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SubTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = LpSpacing.s))
}
