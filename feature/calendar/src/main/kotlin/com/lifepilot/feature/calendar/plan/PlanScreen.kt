package com.lifepilot.feature.calendar.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.component.color
import com.lifepilot.core.designsystem.component.dueDateLabel
import com.lifepilot.core.designsystem.component.durationLabel
import com.lifepilot.core.designsystem.component.label
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.PlanBlock
import com.lifepilot.domain.model.SchedulingStrategy
import com.lifepilot.domain.model.UnplannedReason
import com.lifepilot.domain.model.minutes
import com.lifepilot.feature.calendar.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@Composable
fun PlanScreen(
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    viewModel: PlanViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val undoText = stringResource(R.string.feature_calendar_undo)
    val resources = LocalContext.current.resources

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshClock()
        onPauseOrDispose {}
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PlanEvent.Applied -> {
                    val result = snackbar.showSnackbar(
                        resources.getQuantityString(R.plurals.feature_calendar_plan_applied, event.count, event.count),
                        undoText, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undo(event.previous)
                }
            }
        }
    }

    PlanContent(
        state = state,
        snackbar = snackbar,
        onBack = onBack,
        onDate = viewModel::setDate,
        onStrategy = viewModel::setStrategy,
        onUseWorkHours = viewModel::setUseWorkHours,
        onBreaks = viewModel::setBreaks,
        onSkip = viewModel::skip,
        onRestoreSkipped = viewModel::restoreSkipped,
        onOpenTask = onOpenTask,
        onApply = viewModel::apply,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlanContent(
    state: PlanUiState?,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onDate: (LocalDate) -> Unit,
    onStrategy: (SchedulingStrategy) -> Unit,
    onUseWorkHours: (Boolean) -> Unit,
    onBreaks: (Boolean) -> Unit,
    onSkip: (Long) -> Unit,
    onRestoreSkipped: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onApply: () -> Unit,
) {
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_calendar_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_calendar_plan_title)) },
            )
        },
        bottomBar = {
            val count = state?.plan?.suggested?.size ?: 0
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = onApply,
                    enabled = count > 0 && state?.applying == false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = LpSpacing.l, vertical = LpSpacing.m)
                        .testTag("plan_apply"),
                ) {
                    Text(
                        if (count == 0) stringResource(R.string.feature_calendar_plan_nothing_to_add)
                        else pluralStringResource(R.plurals.feature_calendar_plan_apply, count, count),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state == null) return@Scaffold
        val is24 = state.timeFormat.is24Hour()
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = LpSpacing.xl),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            ) {
                item(key = "dates") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                        listOf(state.today to R.string.feature_calendar_today, state.today.plusDays(1) to R.string.feature_calendar_tomorrow)
                            .forEach { (date, label) ->
                                FilterChip(selected = state.date == date, onClick = { onDate(date) }, label = { Text(stringResource(label)) })
                            }
                        AssistChip(
                            onClick = { showDatePicker = true },
                            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp)) },
                            label = { Text(dueDateLabel(state.date, state.today)) },
                        )
                    }
                }
                item(key = "summary") { Summary(state) }
                item(key = "strategy") {
                    LpSegmentedChoice(
                        options = SchedulingStrategy.entries,
                        selected = state.strategy,
                        onSelect = onStrategy,
                        label = { it.label() },
                    )
                }
                item(key = "work") {
                    SwitchRow(stringResource(R.string.feature_calendar_plan_use_work_hours), state.useWorkHours, onUseWorkHours, "plan_work_hours")
                }
                item(key = "breaks") {
                    SwitchRow(stringResource(R.string.feature_calendar_plan_breaks), state.breaks, onBreaks, "plan_breaks")
                }

                item(key = "timeline_title") { Title(stringResource(R.string.feature_calendar_plan_timeline)) }
                if (state.plan.blocks.isEmpty()) {
                    item(key = "empty") {
                        Hint(
                            stringResource(
                                when {
                                    state.plan.freeMinutes == 0 -> R.string.feature_calendar_plan_no_free_time
                                    else -> R.string.feature_calendar_plan_nothing
                                },
                            ),
                        )
                    }
                }
                items(state.plan.blocks, key = { it.key() }) { block ->
                    BlockRow(block, is24, onSkip = onSkip, onOpenTask = onOpenTask)
                }
                if (state.skippedCount > 0) {
                    item(key = "skipped") {
                        TextButton(onClick = onRestoreSkipped) {
                            Text(pluralStringResource(R.plurals.feature_calendar_plan_skipped, state.skippedCount, state.skippedCount))
                        }
                    }
                }
                if (state.plan.unplanned.isNotEmpty()) {
                    item(key = "unplanned_title") { Title(stringResource(R.string.feature_calendar_plan_did_not_fit)) }
                    items(state.plan.unplanned, key = { "u${it.task.id}" }) { item ->
                        ListItem(
                            headlineContent = { Text(item.task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    stringResource(
                                        when (item.reason) {
                                            UnplannedReason.TOO_LONG -> R.string.feature_calendar_plan_too_long
                                            UnplannedReason.NO_TIME_LEFT -> R.string.feature_calendar_plan_no_time_left
                                        },
                                    ),
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.padding(horizontal = 0.dp),
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker && state != null) {
        val todayMillis = state.today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    showDatePicker = false
                }) { Text(stringResource(R.string.feature_calendar_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.feature_calendar_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

private fun PlanBlock.key(): String = when (this) {
    is PlanBlock.Suggested -> "s${task.id}"
    is PlanBlock.Fixed -> "f${task.id}"
    is PlanBlock.Break -> "b$start"
}

@Composable
private fun Summary(state: PlanUiState) {
    val plan = state.plan
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
            Text(
                pluralStringResource(R.plurals.feature_calendar_plan_summary_tasks, plan.suggested.size, plan.suggested.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            val breakMinutes = plan.blocks.filterIsInstance<PlanBlock.Break>().sumOf { it.minutes() }
            val freeLeft = (plan.freeMinutes - plan.plannedMinutes - breakMinutes).coerceAtLeast(0)
            Text(
                stringResource(R.string.feature_calendar_plan_summary_time, durationOrZero(plan.plannedMinutes), durationOrZero(freeLeft)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun durationOrZero(minutes: Int): String = if (minutes <= 0) stringResource(R.string.feature_calendar_zero_minutes) else durationLabel(minutes)

@Composable
private fun BlockRow(block: PlanBlock, is24: Boolean, onSkip: (Long) -> Unit, onOpenTask: (Long) -> Unit) {
    val locale = currentLocale()
    fun clock(t: LocalDateTime) = formatTime(t.toLocalTime(), is24, locale)
    val range = "${clock(block.start)} – ${clock(block.end)}"
    when (block) {
        is PlanBlock.Break -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.m, vertical = LpSpacing.xs),
        ) {
            Icon(Icons.Outlined.FreeBreakfast, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.feature_calendar_plan_break, durationLabel(block.minutes())) + " · " + range,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        is PlanBlock.Suggested -> Surface(
            onClick = { onOpenTask(block.task.id) },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth().testTag("plan_block_${block.task.id}"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = LpSpacing.m)) {
                Surface(
                    color = block.task.priority.color(),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.size(width = 4.dp, height = 36.dp),
                ) {}
                Column(Modifier.weight(1f).padding(horizontal = LpSpacing.m, vertical = LpSpacing.m)) {
                    Text(block.task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "$range · ${durationLabel(block.minutes())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onSkip(block.task.id) }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_calendar_plan_skip, block.task.title))
                }
            }
        }
        is PlanBlock.Fixed -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.m, vertical = LpSpacing.s),
        ) {
            Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text(block.task.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$range · ${stringResource(R.string.feature_calendar_plan_already_set)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag)) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = LpSpacing.m).semantics { heading() },
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
