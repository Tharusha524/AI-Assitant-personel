package com.lifepilot.feature.projects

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.domain.model.GoalDraft
import com.lifepilot.domain.model.ProjectDraftError
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.model.TaskDraft
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun ProjectEditorScreen(onClose: () -> Unit, viewModel: ProjectEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onClose() } }
    ProjectEditorContent(
        state = state,
        today = viewModel.today,
        onEdit = viewModel::edit,
        onAddMilestone = viewModel::addMilestone,
        onSave = viewModel::save,
        onClose = onClose,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectEditorContent(
    state: ProjectEditorUiState,
    today: LocalDate,
    onEdit: ((ProjectEditorDraft) -> ProjectEditorDraft) -> Unit,
    onAddMilestone: () -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var datePickerFor by rememberSaveable { mutableStateOf<Long?>(null) } // START_DATE, DEADLINE or a milestone key
    val tryClose = { if (state.hasChanges) showDiscard = true else onClose() }
    BackHandler(enabled = state.hasChanges) { showDiscard = true }
    val draft = state.draft
    val errors = state.errors
    val locale = currentLocale()
    // After "Add milestone", the new row gets the cursor and the keyboard.
    var focusNewMilestone by remember { mutableStateOf(false) }
    val newMilestoneFocus = remember { FocusRequester() }
    LaunchedEffect(draft.milestones.size) {
        if (focusNewMilestone) {
            focusNewMilestone = false
            runCatching { newMilestoneFocus.requestFocus() }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = tryClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_projects_close))
                    }
                },
                title = { Text(stringResource(if (state.isNew) R.string.feature_projects_new else R.string.feature_projects_edit)) },
                actions = {
                    TextButton(
                        onClick = onSave,
                        enabled = !state.loading && !state.saving && !state.missing,
                        modifier = Modifier.testTag("project_save"),
                    ) { Text(stringResource(R.string.feature_projects_save)) }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.missing -> Text(stringResource(R.string.feature_projects_missing), Modifier.padding(LpSpacing.xl))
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
                        value = draft.name,
                        onValueChange = { text -> onEdit { it.copy(name = text) } },
                        placeholder = { Text(stringResource(R.string.feature_projects_name_hint), style = MaterialTheme.typography.headlineSmall) },
                        textStyle = MaterialTheme.typography.headlineSmall,
                        isError = ProjectDraftError.NAME_BLANK in errors || ProjectDraftError.NAME_TOO_LONG in errors,
                        supportingText = when {
                            ProjectDraftError.NAME_BLANK in errors -> { { Text(stringResource(R.string.feature_projects_error_name_blank)) } }
                            ProjectDraftError.NAME_TOO_LONG in errors -> { { Text(stringResource(R.string.feature_projects_error_too_long)) } }
                            else -> null
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = plainFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("project_name_field"),
                    )
                    TextField(
                        value = draft.description,
                        onValueChange = { text -> onEdit { it.copy(description = text) } },
                        placeholder = { Text(stringResource(R.string.feature_projects_description_hint)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = plainFieldColors(),
                        isError = ProjectDraftError.DESCRIPTION_TOO_LONG in errors,
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HorizontalDivider(Modifier.padding(vertical = LpSpacing.s))

                    FieldTitle(stringResource(R.string.feature_projects_status))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                        ProjectStatus.entries.forEach { status ->
                            FilterChip(
                                selected = draft.status == status,
                                onClick = { onEdit { it.copy(status = status) } },
                                label = { Text(statusLabel(status)) },
                                modifier = Modifier.testTag("project_status_${status.name}"),
                            )
                        }
                    }

                    FieldTitle(stringResource(R.string.feature_projects_start_date))
                    DateChip(draft.startEpochDay, locale, onPick = { datePickerFor = START_DATE }, onClear = { onEdit { it.copy(startEpochDay = null) } })
                    FieldTitle(stringResource(R.string.feature_projects_deadline))
                    DateChip(
                        draft.deadlineEpochDay,
                        locale,
                        onPick = { datePickerFor = DEADLINE },
                        onClear = { onEdit { it.copy(deadlineEpochDay = null) } },
                        tag = "project_deadline",
                    )
                    if (ProjectDraftError.DEADLINE_BEFORE_START in errors) {
                        Text(
                            stringResource(R.string.feature_projects_error_deadline),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    FieldTitle(stringResource(R.string.feature_projects_milestones))
                    Text(
                        stringResource(R.string.feature_projects_milestones_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    draft.milestones.forEachIndexed { index, item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = item.isDone,
                                onCheckedChange = { done -> onEdit { d -> d.copy(milestones = d.milestones.replace(item.key) { it.copy(isDone = done) }) } },
                            )
                            OutlinedTextField(
                                value = item.title,
                                onValueChange = { text -> onEdit { d -> d.copy(milestones = d.milestones.replace(item.key) { it.copy(title = text) }) } },
                                placeholder = { Text(stringResource(R.string.feature_projects_milestone_hint, index + 1)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                                isError = item.title.length > TaskDraft.MAX_TITLE,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("milestone_$index")
                                    .then(if (index == draft.milestones.lastIndex) Modifier.focusRequester(newMilestoneFocus) else Modifier),
                                supportingText = item.targetEpochDay?.let { day ->
                                    { Text(formatLongDate(LocalDate.ofEpochDay(day), locale)) }
                                },
                            )
                            IconButton(onClick = { datePickerFor = item.key }) {
                                Icon(Icons.Outlined.CalendarMonth, contentDescription = stringResource(R.string.feature_projects_milestone_date))
                            }
                            IconButton(onClick = { onEdit { d -> d.copy(milestones = d.milestones.filterNot { it.key == item.key }) } }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_projects_remove_milestone))
                            }
                        }
                    }
                    if (ProjectDraftError.TOO_MANY_MILESTONES in errors || ProjectDraftError.MILESTONE_TOO_LONG in errors) {
                        Text(
                            stringResource(R.string.feature_projects_error_milestones, GoalDraft.MAX_MILESTONES),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (draft.milestones.size < GoalDraft.MAX_MILESTONES) {
                        TextButton(
                            onClick = {
                                focusNewMilestone = true
                                onAddMilestone()
                            },
                            modifier = Modifier.testTag("project_add_milestone"),
                        ) {
                            Icon(Icons.Outlined.Add, null)
                            Text(stringResource(R.string.feature_projects_add_milestone), Modifier.padding(start = LpSpacing.s))
                        }
                    }
                    Box(Modifier.padding(bottom = LpSpacing.xxl))
                }
            }
        }
    }

    datePickerFor?.let { target ->
        val current = when (target) {
            START_DATE -> draft.startEpochDay
            DEADLINE -> draft.deadlineEpochDay ?: draft.startEpochDay
            else -> draft.milestones.firstOrNull { it.key == target }?.targetEpochDay
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (current?.let(LocalDate::ofEpochDay) ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { datePickerFor = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val day = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        onEdit { d ->
                            when (target) {
                                START_DATE -> d.copy(startEpochDay = day)
                                DEADLINE -> d.copy(deadlineEpochDay = day)
                                else -> d.copy(milestones = d.milestones.replace(target) { it.copy(targetEpochDay = day) })
                            }
                        }
                    }
                    datePickerFor = null
                }) { Text(stringResource(R.string.feature_projects_ok)) }
            },
            dismissButton = { TextButton(onClick = { datePickerFor = null }) { Text(stringResource(R.string.feature_projects_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.feature_projects_discard_title)) },
            confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.feature_projects_discard)) } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.feature_projects_keep_editing)) } },
        )
    }
}

private const val START_DATE = -1L
private const val DEADLINE = -2L

@Composable
private fun DateChip(epochDay: Long?, locale: java.util.Locale, onPick: () -> Unit, onClear: () -> Unit, tag: String = "") {
    if (epochDay == null) {
        AssistChip(
            onClick = onPick,
            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null) },
            label = { Text(stringResource(R.string.feature_projects_pick_date)) },
            modifier = if (tag.isEmpty()) Modifier else Modifier.testTag(tag),
        )
    } else {
        InputChip(
            selected = true,
            onClick = onPick,
            label = { Text(formatLongDate(LocalDate.ofEpochDay(epochDay), locale)) },
            trailingIcon = {
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_projects_clear_date))
                }
            },
        )
    }
}

private fun List<MilestoneItem>.replace(key: Long, change: (MilestoneItem) -> MilestoneItem) =
    map { if (it.key == key) change(it) else it }

@Composable
private fun FieldTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = LpSpacing.m),
    )
}

@Composable
private fun plainFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent,
)
