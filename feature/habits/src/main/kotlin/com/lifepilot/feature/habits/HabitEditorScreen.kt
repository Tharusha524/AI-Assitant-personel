package com.lifepilot.feature.habits

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.component.LpTimeField
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.HabitDraftError
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.toMinuteOfDay
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle

@Composable
fun HabitEditorScreen(onClose: () -> Unit, viewModel: HabitEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onClose() } }
    HabitEditorContent(
        state = state,
        stats = stats,
        timeFormat = timeFormat,
        onEdit = viewModel::edit,
        onSave = viewModel::save,
        onClose = onClose,
        onSetArchived = viewModel::setArchived,
        onDelete = viewModel::delete,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditorContent(
    state: HabitEditorUiState,
    stats: HabitStats?,
    timeFormat: TimeFormat,
    onEdit: ((HabitEditorDraft) -> HabitEditorDraft) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onSetArchived: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val tryClose = { if (state.hasChanges) showDiscard = true else onClose() }
    BackHandler(enabled = state.hasChanges) { showDiscard = true }
    val draft = state.draft
    val errors = state.errors
    val locale = currentLocale()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = tryClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_habits_close))
                    }
                },
                title = { Text(stringResource(if (state.isNew) R.string.feature_habits_new else R.string.feature_habits_edit)) },
                actions = {
                    TextButton(
                        onClick = onSave,
                        enabled = !state.loading && !state.saving && !state.missing,
                        modifier = Modifier.testTag("habit_save"),
                    ) { Text(stringResource(R.string.feature_habits_save)) }
                    if (!state.isNew && !state.missing) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_habits_more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (state.archived) R.string.feature_habits_unarchive else R.string.feature_habits_archive)) },
                                    leadingIcon = { Icon(if (state.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
                                    onClick = { showMenu = false; onSetArchived(!state.archived) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_habits_delete)) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { showMenu = false; confirmDelete = true },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.missing -> Text(stringResource(R.string.feature_habits_missing), Modifier.padding(LpSpacing.xl))
                else -> Column(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
                ) {
                    TextField(
                        value = draft.title,
                        onValueChange = { text -> onEdit { it.copy(title = text) } },
                        placeholder = { Text(stringResource(R.string.feature_habits_title_hint), style = MaterialTheme.typography.headlineSmall) },
                        textStyle = MaterialTheme.typography.headlineSmall,
                        isError = HabitDraftError.TITLE_BLANK in errors || HabitDraftError.TITLE_TOO_LONG in errors,
                        supportingText = when {
                            HabitDraftError.TITLE_BLANK in errors -> { { Text(stringResource(R.string.feature_habits_error_title_blank)) } }
                            HabitDraftError.TITLE_TOO_LONG in errors -> { { Text(stringResource(R.string.feature_habits_error_title_long)) } }
                            else -> null
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            errorContainerColor = Color.Transparent,
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("habit_title_field"),
                    )

                    if (stats != null) StatsRow(stats)
                    HorizontalDivider(Modifier.padding(vertical = LpSpacing.s))

                    FieldTitle(stringResource(R.string.feature_habits_how_often))
                    LpSegmentedChoice(
                        options = HabitFrequency.entries,
                        selected = draft.frequency,
                        onSelect = { choice -> onEdit { it.copy(frequency = choice) } },
                        label = { it.label() },
                    )
                    when (draft.frequency) {
                        HabitFrequency.DAILY -> Unit
                        HabitFrequency.WEEKDAYS -> FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                            DayOfWeek.entries.forEach { day ->
                                val on = day.value in draft.days
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        onEdit { d -> d.copy(days = if (on) d.days - day.value else (d.days + day.value).sorted()) }
                                    },
                                    label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                                )
                            }
                        }
                        HabitFrequency.TIMES_PER_WEEK -> FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                            (1..7).forEach { times ->
                                FilterChip(
                                    selected = draft.timesPerWeek == times,
                                    onClick = { onEdit { it.copy(timesPerWeek = times) } },
                                    label = { Text(times.toString()) },
                                )
                            }
                        }
                    }
                    if (HabitDraftError.SCHEDULE_INVALID in errors) {
                        Text(
                            stringResource(R.string.feature_habits_error_days),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    FieldTitle(stringResource(R.string.feature_habits_reminder))
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.feature_habits_daily_reminder)) },
                        supportingContent = { Text(stringResource(R.string.feature_habits_daily_reminder_desc)) },
                        trailingContent = {
                            Switch(
                                checked = draft.reminderMinute != null,
                                onCheckedChange = { on ->
                                    onEdit { it.copy(reminderMinute = if (on) DEFAULT_REMINDER.toMinuteOfDay() else null) }
                                },
                                modifier = Modifier.testTag("habit_reminder_switch"),
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    )
                    draft.reminderTime?.let { time ->
                        LpTimeField(
                            label = stringResource(R.string.feature_habits_remind_at),
                            time = time,
                            is24Hour = timeFormat.is24Hour(),
                            onTimeChange = { picked -> onEdit { it.copy(reminderMinute = picked.toMinuteOfDay()) } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        NotificationPermissionBanner()
                    }
                    Box(Modifier.padding(bottom = LpSpacing.xxl))
                }
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.feature_habits_discard_title)) },
            confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.feature_habits_discard)) } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.feature_habits_keep_editing)) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_habits_delete_title)) },
            text = { Text(stringResource(R.string.feature_habits_delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.feature_habits_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_habits_cancel)) } },
        )
    }
}

@Composable
private fun StatsRow(stats: HabitStats) {
    Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s), modifier = Modifier.fillMaxWidth()) {
        StatTile(pluralStringResource(R.plurals.feature_habits_days, stats.currentStreak, stats.currentStreak), stringResource(R.string.feature_habits_current_streak), Modifier.weight(1f))
        StatTile(pluralStringResource(R.plurals.feature_habits_days, stats.bestStreak, stats.bestStreak), stringResource(R.string.feature_habits_best_streak), Modifier.weight(1f))
        StatTile("${(stats.completionRate * 100).toInt()}%", stringResource(R.string.feature_habits_rate), Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = modifier) {
        Column(Modifier.padding(LpSpacing.m), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HabitFrequency.label(): String = stringResource(
    when (this) {
        HabitFrequency.DAILY -> R.string.feature_habits_freq_daily
        HabitFrequency.WEEKDAYS -> R.string.feature_habits_freq_days
        HabitFrequency.TIMES_PER_WEEK -> R.string.feature_habits_freq_weekly
    },
)

@Composable
private fun FieldTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = LpSpacing.m),
    )
}

private val DEFAULT_REMINDER: LocalTime = LocalTime.of(20, 0)
