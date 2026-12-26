package com.lifepilot.feature.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.component.ProgressRing
import com.lifepilot.core.designsystem.component.TaskRow
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.Milestone
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.model.ScheduleHealth
import com.lifepilot.domain.model.Task

@Composable
fun ProjectDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddTask: (Long) -> Unit,
    onOpenNote: (Long) -> Unit,
    onAddNote: (Long) -> Unit,
    viewModel: ProjectDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onBack() } }
    ProjectDetailContent(
        state = state,
        onBack = onBack,
        onEdit = { onEdit(viewModel.projectId) },
        onAddTask = { onAddTask(viewModel.projectId) },
        onOpenTask = onOpenTask,
        onToggleTask = viewModel::toggleTaskDone,
        onToggleMilestone = viewModel::setMilestoneDone,
        onSetStatus = viewModel::setStatus,
        onOpenNote = onOpenNote,
        onAddNote = { onAddNote(viewModel.projectId) },
        onDelete = viewModel::delete,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailContent(
    state: ProjectDetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddTask: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleTask: (Task) -> Unit,
    onToggleMilestone: (Long, Boolean) -> Unit,
    onSetStatus: (ProjectStatus) -> Unit,
    onOpenNote: (Long) -> Unit,
    onAddNote: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val ready = state as? ProjectDetailUiState.Ready

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_projects_back))
                    }
                },
                title = {},
                actions = {
                    if (ready != null) {
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("project_edit")) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.feature_projects_edit))
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_projects_more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                ProjectStatus.entries.filter { it != ready.project.status }.forEach { status ->
                                    DropdownMenuItem(
                                        text = { Text(statusLabel(status)) },
                                        onClick = { showMenu = false; onSetStatus(status) },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_projects_delete)) },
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
            when (state) {
                ProjectDetailUiState.Loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                ProjectDetailUiState.Missing -> Text(stringResource(R.string.feature_projects_missing), Modifier.padding(LpSpacing.xl))
                is ProjectDetailUiState.Ready -> ProjectDetailBody(
                    state, onAddTask, onOpenTask, onToggleTask, onToggleMilestone, onSetStatus, onOpenNote, onAddNote,
                )
            }
        }
    }

    if (confirmDelete && ready != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_projects_delete_title)) },
            text = { Text(stringResource(R.string.feature_projects_delete_body, ready.project.name)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.feature_projects_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_projects_cancel)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectDetailBody(
    state: ProjectDetailUiState.Ready,
    onAddTask: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleTask: (Task) -> Unit,
    onToggleMilestone: (Long, Boolean) -> Unit,
    onSetStatus: (ProjectStatus) -> Unit,
    onOpenNote: (Long) -> Unit,
    onAddNote: () -> Unit,
) {
    val project = state.project
    val d = state.dashboard
    val locale = currentLocale()
    val accent = project.colorArgb?.let(::Color) ?: MaterialTheme.colorScheme.primary
    val warn = d.health == ScheduleHealth.BEHIND || d.health == ScheduleHealth.OVERDUE
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = LpSpacing.l),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                ProgressRing(
                    progress = d.progress,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    progressColor = accent,
                    size = 88.dp,
                ) { Text(percentText(d.progress), style = MaterialTheme.typography.titleMedium) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                    Text(project.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("project_title"))
                    Text(
                        listOfNotNull(
                            statusLabel(project.status),
                            when (d.health) {
                                ScheduleHealth.ON_TRACK -> stringResource(R.string.feature_projects_health_on_track)
                                ScheduleHealth.BEHIND -> stringResource(R.string.feature_projects_health_behind)
                                ScheduleHealth.OVERDUE -> stringResource(R.string.feature_projects_health_overdue)
                                ScheduleHealth.NO_DATES, ScheduleHealth.DONE -> null
                            },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("project_health"),
                    )
                    val start = project.startDate
                    val deadline = project.deadline
                    val dates = when {
                        start != null && deadline != null ->
                            stringResource(R.string.feature_projects_dates, formatLongDate(start, locale), formatLongDate(deadline, locale))
                        deadline != null -> stringResource(R.string.feature_projects_deadline_on, formatLongDate(deadline, locale))
                        start != null -> stringResource(R.string.feature_projects_starts, formatLongDate(start, locale))
                        else -> null
                    }
                    dates?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (project.status.isOpen) {
                        project.daysLeft(state.today)?.let {
                            Text(
                                daysLeftText(it),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (it < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
                verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                modifier = Modifier.padding(top = LpSpacing.s),
            ) {
                StatTile(d.openTasks, stringResource(R.string.feature_projects_stat_open), "project_stat_open")
                StatTile(d.done, stringResource(R.string.feature_projects_stat_done), "project_stat_done")
                StatTile(d.overdueTasks, stringResource(R.string.feature_projects_stat_overdue), "project_stat_overdue", alert = d.overdueTasks > 0)
                StatTile(d.dueSoon, stringResource(R.string.feature_projects_stat_due_soon), "project_stat_due_soon")
            }
        }
        d.timeElapsed?.takeIf { project.status.isOpen }?.let { elapsed ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs), modifier = Modifier.padding(top = LpSpacing.s)) {
                    Text(
                        stringResource(R.string.feature_projects_time_used, percentText(elapsed), percentText(d.progress)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        progress = { elapsed },
                        color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.fillMaxWidth(),
                        drawStopIndicator = {},
                    )
                }
            }
        }
        d.nextMilestone?.let { next ->
            item {
                Text(
                    stringResource(R.string.feature_projects_next_milestone, next.title) +
                        (next.targetDate?.let { " · " + formatLongDate(it, locale) } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (project.description.isNotBlank()) {
            item { Text(project.description, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = LpSpacing.s)) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s), modifier = Modifier.padding(top = LpSpacing.s)) {
                if (project.status.isOpen) {
                    FilledTonalButton(onClick = { onSetStatus(ProjectStatus.COMPLETED) }, modifier = Modifier.testTag("project_complete")) {
                        Icon(Icons.Outlined.CheckCircle, null)
                        Text(stringResource(R.string.feature_projects_mark_complete), Modifier.padding(start = LpSpacing.s))
                    }
                } else {
                    OutlinedButton(onClick = { onSetStatus(ProjectStatus.ACTIVE) }) {
                        Icon(Icons.Outlined.Replay, null)
                        Text(stringResource(R.string.feature_projects_reopen), Modifier.padding(start = LpSpacing.s))
                    }
                }
            }
        }

        item { LpSectionHeader(stringResource(R.string.feature_projects_milestones)) }
        if (project.milestones.isEmpty()) {
            item { Hint(stringResource(R.string.feature_projects_no_milestones)) }
        }
        items(project.milestones, key = { "m${it.id}" }) { milestone ->
            MilestoneRow(milestone, onToggle = { onToggleMilestone(milestone.id, it) })
        }

        item { SectionWithAction(stringResource(R.string.feature_projects_tasks), stringResource(R.string.feature_projects_add_task), "project_add_task", onAddTask) }
        if (state.tasks.isEmpty()) {
            item { Hint(stringResource(R.string.feature_projects_no_tasks)) }
        }
        items(state.tasks, key = { "t${it.id}" }) { task ->
            TaskRow(
                task = task,
                today = state.today,
                now = state.now,
                is24Hour = state.timeFormat.is24Hour(),
                onToggleDone = { onToggleTask(task) },
                onClick = { onOpenTask(task.id) },
            )
        }

        item { SectionWithAction(stringResource(R.string.feature_projects_notes), stringResource(R.string.feature_projects_add_note), "project_add_note", onAddNote) }
        if (state.notes.isEmpty()) {
            item { Hint(stringResource(R.string.feature_projects_no_notes)) }
        }
        items(state.notes, key = { "n${it.id}" }) { note -> NoteRow(note, onClick = { onOpenNote(note.id) }) }
        item { Box(Modifier.padding(bottom = LpSpacing.xxl)) }
    }
}

@Composable
private fun StatTile(value: Int, label: String, tag: String, alert: Boolean = false) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (alert) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.widthIn(min = 76.dp).testTag(tag),
    ) {
        Column(Modifier.padding(horizontal = LpSpacing.m, vertical = LpSpacing.s)) {
            Text(
                value.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = if (alert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (alert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionWithAction(title: String, action: String, tag: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LpSectionHeader(title, Modifier.weight(1f))
        TextButton(onClick = onClick, modifier = Modifier.padding(top = LpSpacing.m).testTag(tag)) {
            Icon(Icons.Outlined.Add, null)
            Text(action)
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun NoteRow(note: Note, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
            modifier = Modifier.padding(vertical = LpSpacing.s, horizontal = LpSpacing.xs),
        ) {
            Icon(
                if (note.pinned) Icons.Outlined.PushPin else Icons.AutoMirrored.Outlined.StickyNote2,
                contentDescription = if (note.pinned) stringResource(R.string.feature_projects_pinned) else null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(note.displayTitle, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val preview = if (note.title.isBlank()) note.body.lines().drop(1).joinToString(" ").trim() else note.body.replace('\n', ' ').trim()
                if (preview.isNotEmpty()) {
                    Text(
                        preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MilestoneRow(milestone: Milestone, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = milestone.isDone, role = Role.Checkbox, onValueChange = onToggle),
    ) {
        Checkbox(checked = milestone.isDone, onCheckedChange = null, modifier = Modifier.padding(LpSpacing.m))
        Column(Modifier.weight(1f)) {
            Text(
                milestone.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (milestone.isDone) TextDecoration.LineThrough else null,
                color = if (milestone.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            milestone.targetDate?.let {
                Text(formatLongDate(it, currentLocale()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
