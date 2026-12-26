package com.lifepilot.feature.focus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.component.ProgressRing
import com.lifepilot.core.designsystem.component.durationLabel
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.UserPreferences
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.util.Locale

@Composable
fun FocusScreen(
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    viewModel: FocusViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    FocusContent(
        state = state,
        onBack = onBack,
        onOpenTask = onOpenTask,
        onPickTask = viewModel::pickTask,
        onPickKind = viewModel::pickKind,
        onSetMinutes = viewModel::setMinutes,
        onStart = viewModel::start,
        onStop = viewModel::stop,
        onTimeUp = viewModel::refresh,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusContent(
    state: FocusUiState?,
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onPickTask: (Long?) -> Unit,
    onPickKind: (FocusKind) -> Unit,
    onSetMinutes: (FocusKind, Int) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onTimeUp: () -> Unit,
    clock: () -> Instant = Instant::now,
) {
    var showTaskPicker by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_focus_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_focus_title)) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state == null) {
                CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                return@Box
            }
            val running = state.running
            // Ticks once a second, only while a session runs and this screen is shown.
            var now by remember { mutableStateOf(clock()) }
            LaunchedEffect(running?.id) {
                now = clock()
                while (running != null) {
                    now = clock()
                    if (!now.isBefore(running.plannedEnd)) {
                        onTimeUp()
                        break
                    }
                    delay(1_000L - now.toEpochMilli() % 1_000L)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(LpSpacing.l),
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = LpSpacing.l, vertical = LpSpacing.m),
            ) {
                val kind = running?.kind ?: state.nextKind
                val plannedMinutes = running?.plannedMinutes ?: if (kind == FocusKind.FOCUS) state.focusMinutes else state.breakMinutes
                val remaining = running?.remaining(now) ?: Duration.ofMinutes(plannedMinutes.toLong())
                val fraction = if (running == null) 1f else remaining.toMillis().toFloat() / Duration.ofMinutes(plannedMinutes.toLong()).toMillis()

                if (running == null) {
                    LpSegmentedChoice(
                        options = FocusKind.entries,
                        selected = state.nextKind,
                        onSelect = onPickKind,
                        label = { stringResource(if (it == FocusKind.FOCUS) R.string.feature_focus_kind_focus else R.string.feature_focus_kind_break) },
                        modifier = Modifier.testTag("focus_kind"),
                    )
                }

                ProgressRing(
                    progress = fraction,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    progressColor = if (kind == FocusKind.FOCUS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                    size = 240.dp,
                    strokeWidth = 14.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(
                                when {
                                    running == null -> R.string.feature_focus_ready
                                    kind == FocusKind.FOCUS -> R.string.feature_focus_focusing
                                    else -> R.string.feature_focus_on_break
                                },
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            countdownText(remaining),
                            style = MaterialTheme.typography.displayMedium,
                            modifier = Modifier.testTag("focus_countdown"),
                        )
                        if (running != null) {
                            Text(
                                stringResource(R.string.feature_focus_keeps_running),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 160.dp),
                            )
                        }
                    }
                }

                if (running == null) {
                    val choices = if (kind == FocusKind.FOCUS) UserPreferences.FOCUS_CHOICES else UserPreferences.BREAK_CHOICES
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                        choices.forEach { minutes ->
                            FilterChip(
                                selected = plannedMinutes == minutes,
                                onClick = { onSetMinutes(kind, minutes) },
                                label = { Text(durationLabel(minutes)) },
                                modifier = Modifier.testTag("focus_len_$minutes"),
                            )
                        }
                    }
                }

                // ---- Task ----
                val task = state.task
                if (running != null) {
                    if (task != null) {
                        AssistChip(
                            onClick = { onOpenTask(task.id) },
                            leadingIcon = { Icon(Icons.Outlined.TaskAlt, null) },
                            label = { Text(task.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                } else if (kind == FocusKind.FOCUS) {
                    AssistChip(
                        onClick = { showTaskPicker = true },
                        leadingIcon = { Icon(Icons.Outlined.TaskAlt, null) },
                        label = {
                            Text(
                                task?.title ?: stringResource(R.string.feature_focus_pick_task),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier.testTag("focus_task"),
                    )
                }
                if (task != null && state.taskMinutes > 0) {
                    Text(
                        stringResource(R.string.feature_focus_on_task_so_far, durationLabel(state.taskMinutes.toInt())),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (running == null) {
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("focus_start"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null)
                        Text(
                            stringResource(if (kind == FocusKind.FOCUS) R.string.feature_focus_start else R.string.feature_focus_start_break),
                            Modifier.padding(start = LpSpacing.s),
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("focus_stop"),
                    ) {
                        Icon(Icons.Outlined.Stop, null)
                        Text(stringResource(R.string.feature_focus_stop), Modifier.padding(start = LpSpacing.s))
                    }
                }

                StatsCard(state)
            }
        }
    }

    if (showTaskPicker && state != null) {
        AlertDialog(
            onDismissRequest = { showTaskPicker = false },
            title = { Text(stringResource(R.string.feature_focus_pick_task)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.feature_focus_no_task)) },
                            modifier = Modifier.clickable { onPickTask(null); showTaskPicker = false },
                        )
                    }
                    items(state.openTasks, key = { it.id }) { task ->
                        ListItem(
                            headlineContent = { Text(task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.clickable { onPickTask(task.id); showTaskPicker = false },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showTaskPicker = false }) { Text(stringResource(R.string.feature_focus_cancel)) } },
        )
    }
}

@Composable
private fun StatsCard(state: FocusUiState) {
    val stats = state.stats
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(LpSpacing.l), horizontalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
            Stat(durationLabel(stats.todayMinutes.toInt()), stringResource(R.string.feature_focus_today), Modifier.weight(1f))
            Stat(
                stats.sessionsToday.toString(),
                pluralStringResource(R.plurals.feature_focus_sessions, stats.sessionsToday),
                Modifier.weight(1f),
            )
            Stat(durationLabel(stats.weekMinutes.toInt()), stringResource(R.string.feature_focus_this_week), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun countdownText(remaining: Duration): String {
    val total = (remaining.toMillis() + 999) / 1000 // round up, so 0:00 shows only at the very end
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%02d:%02d", m, s)
}
