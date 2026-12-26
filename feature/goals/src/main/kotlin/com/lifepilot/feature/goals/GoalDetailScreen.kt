package com.lifepilot.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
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
import com.lifepilot.domain.model.GoalStatus
import com.lifepilot.domain.model.Milestone
import com.lifepilot.domain.model.Task

@Composable
fun GoalDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
    onAddTask: (Long) -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onBack() } }
    GoalDetailContent(
        state = state,
        onBack = onBack,
        onEdit = { onEdit(viewModel.goalId) },
        onAddTask = { onAddTask(viewModel.goalId) },
        onOpenTask = onOpenTask,
        onToggleTask = viewModel::toggleTaskDone,
        onToggleMilestone = viewModel::setMilestoneDone,
        onSetStatus = viewModel::setStatus,
        onDelete = viewModel::delete,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailContent(
    state: GoalDetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAddTask: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleTask: (Task) -> Unit,
    onToggleMilestone: (Long, Boolean) -> Unit,
    onSetStatus: (GoalStatus) -> Unit,
    onDelete: () -> Unit,
) {
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val ready = state as? GoalDetailUiState.Ready

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_goals_back))
                    }
                },
                title = {},
                actions = {
                    if (ready != null) {
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("goal_edit")) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.feature_goals_edit))
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_goals_more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                if (ready.goal.status != GoalStatus.ARCHIVED) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.feature_goals_archive)) },
                                        leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                                        onClick = { showMenu = false; onSetStatus(GoalStatus.ARCHIVED) },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_goals_delete)) },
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
                GoalDetailUiState.Loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                GoalDetailUiState.Missing -> Text(stringResource(R.string.feature_goals_missing), Modifier.padding(LpSpacing.xl))
                is GoalDetailUiState.Ready -> GoalDetailBody(state, onAddTask, onOpenTask, onToggleTask, onToggleMilestone, onSetStatus)
            }
        }
    }

    if (confirmDelete && ready != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_goals_delete_title)) },
            text = { Text(stringResource(R.string.feature_goals_delete_body, ready.goal.title)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.feature_goals_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_goals_cancel)) } },
        )
    }
}

@Composable
private fun GoalDetailBody(
    state: GoalDetailUiState.Ready,
    onAddTask: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleTask: (Task) -> Unit,
    onToggleMilestone: (Long, Boolean) -> Unit,
    onSetStatus: (GoalStatus) -> Unit,
) {
    val goal = state.goal
    val locale = currentLocale()
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = LpSpacing.l),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                ProgressRing(
                    progress = state.progress.fraction,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    progressColor = MaterialTheme.colorScheme.primary,
                    size = 88.dp,
                ) { Text(percentText(state.progress.fraction), style = MaterialTheme.typography.titleMedium) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                    Text(goal.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("goal_title"))
                    Text(
                        goalSubtitle(GoalItem(goal, state.progress), state.today),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (goal.isOverdue(state.today)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    goal.targetDate?.let {
                        Text(
                            stringResource(R.string.feature_goals_target_on, formatLongDate(it, locale)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (goal.description.isNotBlank()) {
            item { Text(goal.description, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = LpSpacing.s)) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s), modifier = Modifier.padding(top = LpSpacing.s)) {
                when (goal.status) {
                    GoalStatus.ACTIVE -> FilledTonalButton(onClick = { onSetStatus(GoalStatus.COMPLETED) }, modifier = Modifier.testTag("goal_complete")) {
                        Icon(Icons.Outlined.CheckCircle, null)
                        Text(stringResource(R.string.feature_goals_mark_complete), Modifier.padding(start = LpSpacing.s))
                    }
                    GoalStatus.COMPLETED, GoalStatus.ARCHIVED -> OutlinedButton(onClick = { onSetStatus(GoalStatus.ACTIVE) }) {
                        Icon(Icons.Outlined.Replay, null)
                        Text(stringResource(R.string.feature_goals_reopen), Modifier.padding(start = LpSpacing.s))
                    }
                }
            }
        }

        item { LpSectionHeader(stringResource(R.string.feature_goals_milestones)) }
        if (goal.milestones.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.feature_goals_no_milestones),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(goal.milestones, key = { "m${it.id}" }) { milestone ->
            MilestoneRow(milestone, onToggle = { onToggleMilestone(milestone.id, it) })
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LpSectionHeader(stringResource(R.string.feature_goals_tasks), Modifier.weight(1f))
                TextButton(onClick = onAddTask, modifier = Modifier.padding(top = LpSpacing.m).testTag("goal_add_task")) {
                    Icon(Icons.Outlined.Add, null)
                    Text(stringResource(R.string.feature_goals_add_task))
                }
            }
        }
        if (state.tasks.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.feature_goals_no_tasks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
        item { Box(Modifier.padding(bottom = LpSpacing.xxl)) }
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
                Text(
                    formatLongDate(it, currentLocale()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
