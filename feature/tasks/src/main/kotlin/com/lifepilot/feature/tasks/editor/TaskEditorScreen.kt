package com.lifepilot.feature.tasks.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.component.LpTimePickerDialog
import com.lifepilot.core.designsystem.component.dueDateLabel
import com.lifepilot.core.designsystem.component.durationLabel
import com.lifepilot.core.designsystem.component.label
import com.lifepilot.core.designsystem.component.summary
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.RecurrenceFrequency
import com.lifepilot.domain.model.TaskDraftError
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.feature.tasks.R
import com.lifepilot.feature.tasks.categories.NewCategoryDialog
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

@Composable
fun TaskEditorScreen(
    onClose: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onStartFocus: (Long) -> Unit = {},
    onOpenNote: (Long) -> Unit = {},
    onAddNote: (Long) -> Unit = {},
    viewModel: TaskEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                EditorEvent.Closed -> onClose()
                is EditorEvent.Duplicated -> onOpenTask(event.newTaskId)
            }
        }
    }

    TaskEditorContent(
        state = state,
        categories = categories,
        timeFormat = timeFormat,
        today = viewModel.today,
        onEdit = viewModel::edit,
        onSave = viewModel::save,
        onClose = onClose,
        onDelete = viewModel::delete,
        onDuplicate = viewModel::duplicate,
        onToggleComplete = viewModel::toggleComplete,
        onCreateCategory = viewModel::createCategory,
        goals = goals,
        onStartFocus = viewModel.taskId.takeIf { it != 0L }?.let { id -> { onStartFocus(id) } },
        projects = projects,
        notes = notes,
        onOpenNote = onOpenNote,
        onAddNote = viewModel.taskId.takeIf { it != 0L }?.let { id -> { onAddNote(id) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorContent(
    state: EditorUiState,
    categories: List<Category>,
    timeFormat: TimeFormat,
    today: LocalDate,
    onEdit: ((EditorDraft) -> EditorDraft) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleComplete: () -> Unit,
    onCreateCategory: (String, Int?) -> Unit,
    goals: List<Goal> = emptyList(),
    /** Null hides the focus button (new tasks). */
    onStartFocus: (() -> Unit)? = null,
    projects: List<Project> = emptyList(),
    notes: List<Note> = emptyList(),
    onOpenNote: (Long) -> Unit = {},
    /** Null hides "Add note" (new tasks). */
    onAddNote: (() -> Unit)? = null,
) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }

    val tryClose = { if (state.hasChanges) showDiscard = true else onClose() }
    BackHandler(enabled = state.hasChanges) { showDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = tryClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_tasks_close))
                    }
                },
                title = {
                    Text(stringResource(if (state.isNew) R.string.feature_tasks_new_task else R.string.feature_tasks_edit_task))
                },
                actions = {
                    TextButton(
                        onClick = onSave,
                        enabled = !state.loading && !state.saving && !state.missing,
                        modifier = Modifier.testTag("editor_save"),
                    ) { Text(stringResource(R.string.feature_tasks_save)) }
                    if (onStartFocus != null && !state.isNew && !state.missing) {
                        IconButton(onClick = onStartFocus, modifier = Modifier.testTag("editor_focus")) {
                            Icon(Icons.Outlined.Timer, contentDescription = stringResource(R.string.feature_tasks_start_focus))
                        }
                    }
                    if (!state.isNew && !state.missing) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_tasks_more_actions))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_tasks_duplicate)) },
                                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                    onClick = { showMenu = false; onDuplicate() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_tasks_delete)) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { showMenu = false; showDelete = true },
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
                state.missing -> Text(
                    stringResource(R.string.feature_tasks_missing),
                    modifier = Modifier.padding(LpSpacing.xl),
                )
                else -> EditorForm(
                    state = state,
                    categories = categories,
                    is24Hour = timeFormat.is24Hour(),
                    today = today,
                    onEdit = onEdit,
                    onToggleComplete = onToggleComplete,
                    onCreateCategory = onCreateCategory,
                    goals = goals,
                    projects = projects,
                    notes = notes,
                    onOpenNote = onOpenNote,
                    onAddNote = onAddNote,
                )
            }
        }
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.feature_tasks_discard_title)) },
            text = { Text(stringResource(R.string.feature_tasks_discard_body)) },
            confirmButton = {
                TextButton(onClick = { showDiscard = false; onClose() }) {
                    Text(stringResource(R.string.feature_tasks_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.feature_tasks_keep_editing)) }
            },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(R.string.feature_tasks_delete_title)) },
            text = { Text(stringResource(R.string.feature_tasks_delete_body, state.original.title)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; onDelete() }) {
                    Text(stringResource(R.string.feature_tasks_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.feature_tasks_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EditorForm(
    state: EditorUiState,
    categories: List<Category>,
    is24Hour: Boolean,
    today: LocalDate,
    onEdit: ((EditorDraft) -> EditorDraft) -> Unit,
    onToggleComplete: () -> Unit,
    onCreateCategory: (String, Int?) -> Unit,
    goals: List<Goal>,
    projects: List<Project>,
    notes: List<Note>,
    onOpenNote: (Long) -> Unit,
    onAddNote: (() -> Unit)?,
) {
    val draft = state.draft
    val errors = state.errors
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showRepeatDialog by rememberSaveable { mutableStateOf(false) }
    var showNewCategory by rememberSaveable { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
    ) {
        // ---- Title and notes ----
        TextField(
            value = draft.title,
            onValueChange = { text -> onEdit { it.copy(title = text) } },
            placeholder = { Text(stringResource(R.string.feature_tasks_title_hint), style = MaterialTheme.typography.headlineSmall) },
            textStyle = MaterialTheme.typography.headlineSmall,
            isError = TaskDraftError.TITLE_BLANK in errors || TaskDraftError.TITLE_TOO_LONG in errors,
            supportingText = when {
                TaskDraftError.TITLE_BLANK in errors -> { { Text(stringResource(R.string.feature_tasks_error_title_blank)) } }
                TaskDraftError.TITLE_TOO_LONG in errors -> { { Text(stringResource(R.string.feature_tasks_error_title_long)) } }
                else -> null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = plainFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("editor_title"),
        )
        TextField(
            value = draft.description,
            onValueChange = { text -> onEdit { it.copy(description = text) } },
            placeholder = { Text(stringResource(R.string.feature_tasks_notes_hint)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = plainFieldColors(),
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        HorizontalDivider(Modifier.padding(vertical = LpSpacing.s))

        // ---- Priority ----
        FieldTitle(stringResource(R.string.feature_tasks_priority))
        LpSegmentedChoice(
            options = Priority.entries,
            selected = draft.priority,
            onSelect = { choice -> onEdit { it.copy(priority = choice) } },
            label = { it.label() },
        )

        // ---- Status (existing tasks) ----
        // ---- Notes ----
        if (onAddNote != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { FieldTitle(stringResource(R.string.feature_tasks_notes)) }
                TextButton(onClick = onAddNote, modifier = Modifier.padding(top = LpSpacing.m).testTag("editor_add_note")) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.feature_tasks_add_note), Modifier.padding(start = LpSpacing.xs))
                }
            }
            notes.forEach { note ->
                Surface(
                    onClick = { onOpenNote(note.id) },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().testTag("editor_note_${note.id}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
                        modifier = Modifier.padding(LpSpacing.m),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.StickyNote2, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(note.displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (!state.isNew) {
            FieldTitle(stringResource(R.string.feature_tasks_status))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                TaskStatus.entries.forEach { status ->
                    FilterChip(
                        selected = draft.status == status,
                        onClick = { onEdit { it.copy(status = status) } },
                        label = { Text(status.label()) },
                    )
                }
            }
        }

        // ---- Due date ----
        FieldTitle(stringResource(R.string.feature_tasks_due))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            val nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            listOf(
                today to R.string.feature_tasks_today,
                today.plusDays(1) to R.string.feature_tasks_tomorrow,
                nextMonday to R.string.feature_tasks_next_week,
            ).forEach { (date, labelRes) ->
                FilterChip(
                    selected = draft.dueDate == date,
                    onClick = { onEdit { it.withDueDate(if (it.dueDate == date) null else date) } },
                    label = { Text(stringResource(labelRes)) },
                )
            }
            AssistChip(
                onClick = { showDatePicker = true },
                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp)) },
                label = {
                    val due = draft.dueDate
                    Text(if (due != null) dueDateLabel(due, today) else stringResource(R.string.feature_tasks_pick_date))
                },
            )
            if (draft.dueDate != null) {
                AssistChip(
                    onClick = { showTimePicker = true },
                    leadingIcon = { Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp)) },
                    label = {
                        val time = draft.dueTime
                        Text(if (time != null) formatTime(time, is24Hour, currentLocale()) else stringResource(R.string.feature_tasks_add_time))
                    },
                )
                if (draft.dueTime != null) {
                    AssistChip(
                        onClick = { onEdit { it.withDueTime(null) } },
                        label = { Text(stringResource(R.string.feature_tasks_clear_time)) },
                    )
                }
            }
        }

        // ---- Reminder ----
        FieldTitle(stringResource(R.string.feature_tasks_reminder))
        ReminderSection(draft = draft, today = today, is24Hour = is24Hour, onEdit = onEdit)

        // ---- Repeat ----
        FieldTitle(stringResource(R.string.feature_tasks_repeat))
        if (draft.dueDate == null) {
            Hint(stringResource(R.string.feature_tasks_repeat_needs_date))
        } else {
            val repeat = draft.repeat
            val isSimple = repeat != null && repeat.interval == 1 && repeat.days.isEmpty()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                FilterChip(
                    selected = repeat == null,
                    onClick = { onEdit { it.copy(repeat = null) } },
                    label = { Text(stringResource(R.string.feature_tasks_repeat_never)) },
                )
                listOf(
                    RecurrenceFrequency.DAILY to R.string.feature_tasks_repeat_daily,
                    RecurrenceFrequency.WEEKLY to R.string.feature_tasks_repeat_weekly,
                    RecurrenceFrequency.MONTHLY to R.string.feature_tasks_repeat_monthly,
                ).forEach { (frequency, labelRes) ->
                    FilterChip(
                        selected = isSimple && repeat?.frequency == frequency,
                        onClick = { onEdit { it.copy(repeat = RepeatDraft(frequency)) } },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
                FilterChip(
                    selected = repeat != null && !isSimple,
                    onClick = { showRepeatDialog = true },
                    label = { Text(stringResource(R.string.feature_tasks_repeat_custom)) },
                )
            }
            if (repeat != null) Hint(repeat.toRecurrence(draft.dueDate).summary())
            if (TaskDraftError.RECURRENCE_INVALID in errors) ErrorText(stringResource(R.string.feature_tasks_error_repeat))
        }

        // ---- Estimate ----
        FieldTitle(stringResource(R.string.feature_tasks_estimate))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            FilterChip(
                selected = draft.estimatedMinutes == null,
                onClick = { onEdit { it.copy(estimatedMinutes = null) } },
                label = { Text(stringResource(R.string.feature_tasks_none)) },
            )
            ESTIMATE_CHOICES.forEach { minutes ->
                FilterChip(
                    selected = draft.estimatedMinutes == minutes,
                    onClick = { onEdit { it.copy(estimatedMinutes = minutes) } },
                    label = { Text(durationLabel(minutes)) },
                )
            }
        }

        // ---- Category ----
        FieldTitle(stringResource(R.string.feature_tasks_category))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            FilterChip(
                selected = draft.categoryId == null,
                onClick = { onEdit { it.copy(categoryId = null) } },
                label = { Text(stringResource(R.string.feature_tasks_none)) },
            )
            categories.forEach { category ->
                FilterChip(
                    selected = draft.categoryId == category.id,
                    onClick = { onEdit { it.copy(categoryId = category.id) } },
                    leadingIcon = { ColorDot(category.colorArgb) },
                    label = { Text(category.name) },
                )
            }
            AssistChip(
                onClick = { showNewCategory = true },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
                label = { Text(stringResource(R.string.feature_tasks_new_category)) },
            )
        }

        // ---- Goal ----
        if (goals.isNotEmpty()) {
            FieldTitle(stringResource(R.string.feature_tasks_goal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                FilterChip(
                    selected = draft.goalId == null,
                    onClick = { onEdit { it.copy(goalId = null) } },
                    label = { Text(stringResource(R.string.feature_tasks_none)) },
                )
                goals.forEach { goal ->
                    FilterChip(
                        selected = draft.goalId == goal.id,
                        onClick = { onEdit { it.copy(goalId = goal.id) } },
                        leadingIcon = { Icon(Icons.Outlined.Flag, null, Modifier.size(18.dp)) },
                        label = { Text(goal.title, maxLines = 1) },
                    )
                }
            }
        }

        // ---- Project ----
        if (projects.isNotEmpty()) {
            FieldTitle(stringResource(R.string.feature_tasks_project))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                FilterChip(
                    selected = draft.projectId == null,
                    onClick = { onEdit { it.copy(projectId = null) } },
                    label = { Text(stringResource(R.string.feature_tasks_none)) },
                )
                projects.forEach { project ->
                    FilterChip(
                        selected = draft.projectId == project.id,
                        onClick = { onEdit { it.copy(projectId = project.id) } },
                        leadingIcon = { Icon(Icons.Outlined.Folder, null, Modifier.size(18.dp)) },
                        label = { Text(project.name, maxLines = 1) },
                        modifier = Modifier.testTag("editor_project_${project.id}"),
                    )
                }
            }
        }

        // ---- Tags ----
        FieldTitle(stringResource(R.string.feature_tasks_tags))
        TagEditor(
            tags = draft.tags,
            onChange = { tags -> onEdit { it.copy(tags = tags) } },
        )
        if (TaskDraftError.TAG_TOO_LONG in errors || TaskDraftError.TOO_MANY_TAGS in errors) {
            ErrorText(stringResource(R.string.feature_tasks_error_tags))
        }

        // ---- Subtasks ----
        FieldTitle(stringResource(R.string.feature_tasks_subtasks))
        SubtaskEditor(
            items = draft.subtasks,
            onChange = { items -> onEdit { it.copy(subtasks = items) } },
        )

        if (!state.isNew) {
            Spacer(Modifier.height(LpSpacing.l))
            val done = draft.status == TaskStatus.COMPLETED
            if (done) {
                FilledTonalButton(onClick = onToggleComplete, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feature_tasks_reopen))
                }
            } else {
                Button(onClick = onToggleComplete, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feature_tasks_mark_done))
                }
            }
        }
        Spacer(Modifier.height(LpSpacing.xxl))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (draft.dueDate ?: today).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onEdit { it.withDueDate(date) }
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.feature_tasks_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.feature_tasks_cancel)) }
            },
        ) { DatePicker(state = pickerState) }
    }
    if (showTimePicker) {
        LpTimePickerDialog(
            title = stringResource(R.string.feature_tasks_due_time),
            initial = draft.dueTime ?: LocalTime.of(9, 0),
            is24Hour = is24Hour,
            onDismiss = { showTimePicker = false },
            onConfirm = { time ->
                onEdit { it.withDueTime(time) }
                showTimePicker = false
            },
        )
    }
    if (showRepeatDialog) {
        RepeatDialog(
            initial = draft.repeat ?: RepeatDraft(RecurrenceFrequency.WEEKLY),
            onDismiss = { showRepeatDialog = false },
            onConfirm = { repeat ->
                onEdit { it.copy(repeat = repeat) }
                showRepeatDialog = false
            },
        )
    }
    if (showNewCategory) {
        NewCategoryDialog(
            onDismiss = { showNewCategory = false },
            onCreate = { name, color ->
                onCreateCategory(name, color)
                showNewCategory = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditor(tags: List<String>, onChange: (List<String>) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val add = {
        val clean = input.trim()
        if (clean.isNotEmpty() && tags.none { it.equals(clean, ignoreCase = true) }) onChange(tags + clean)
        input = ""
    }
    if (tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            tags.forEach { tag ->
                InputChip(
                    selected = false,
                    onClick = { onChange(tags - tag) },
                    label = { Text(tag) },
                    trailingIcon = {
                        Icon(Icons.Outlined.Close, stringResource(R.string.feature_tasks_remove_tag, tag), Modifier.size(16.dp))
                    },
                )
            }
        }
    }
    OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        placeholder = { Text(stringResource(R.string.feature_tasks_add_tag)) },
        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
            if (input.isNotBlank()) {
                IconButton(onClick = add) { Icon(Icons.Outlined.Add, stringResource(R.string.feature_tasks_add_tag)) }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SubtaskEditor(items: List<SubtaskItem>, onChange: (List<SubtaskItem>) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val add = {
        val clean = input.trim()
        if (clean.isNotEmpty()) {
            val key = (items.maxOfOrNull { it.key } ?: -1L) + 1
            onChange(items + SubtaskItem(key = key, title = clean))
        }
        input = ""
    }
    val doneLabel = stringResource(R.string.feature_tasks_subtask_done)
    items.forEach { item ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = item.isDone,
                onCheckedChange = { checked -> onChange(items.map { if (it.key == item.key) it.copy(isDone = checked) else it }) },
                modifier = Modifier.semantics { contentDescription = doneLabel.format(item.title) },
            )
            TextField(
                value = item.title,
                onValueChange = { text -> onChange(items.map { if (it.key == item.key) it.copy(title = text) else it }) },
                colors = plainFieldColors(),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textDecoration = if (item.isDone) TextDecoration.LineThrough else null,
                ),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onChange(items.filterNot { it.key == item.key }) }) {
                Icon(Icons.Outlined.Close, stringResource(R.string.feature_tasks_remove_subtask, item.title))
            }
        }
    }
    OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        placeholder = { Text(stringResource(R.string.feature_tasks_add_subtask)) },
        leadingIcon = { Icon(Icons.Outlined.Add, null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        modifier = Modifier.fillMaxWidth().testTag("editor_add_subtask"),
    )
}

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
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun ColorDot(colorArgb: Int?) {
    Surface(
        shape = CircleShape,
        color = colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.outline,
        modifier = Modifier.size(10.dp),
    ) {}
}

@Composable
private fun plainFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)

private val ESTIMATE_CHOICES = listOf(15, 30, 45, 60, 90, 120, 180)
