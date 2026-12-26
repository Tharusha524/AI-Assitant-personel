package com.lifepilot.feature.projects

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.model.ScheduleHealth
import java.time.LocalDate

@Composable
fun ProjectsScreen(
    onBack: () -> Unit,
    onOpenProject: (Long) -> Unit,
    onAddProject: () -> Unit,
    viewModel: ProjectsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ProjectsContent(state, onBack, onOpenProject, onAddProject)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsContent(
    state: ProjectsUiState?,
    onBack: () -> Unit,
    onOpenProject: (Long) -> Unit,
    onAddProject: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_projects_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_projects_title)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddProject,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_projects_new)) },
                modifier = Modifier.testTag("projects_add"),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state == null -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.open.isEmpty() && state.finished.isEmpty() -> LpEmptyState(
                    icon = Icons.Outlined.Folder,
                    title = stringResource(R.string.feature_projects_empty_title),
                    message = stringResource(R.string.feature_projects_empty_body),
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                ) {
                    if (state.open.isEmpty()) {
                        item { Text(stringResource(R.string.feature_projects_no_open), Modifier.padding(vertical = LpSpacing.l)) }
                    }
                    items(state.open, key = { it.project.id }) { ProjectCard(it, state.today, onClick = { onOpenProject(it.project.id) }) }
                    if (state.finished.isNotEmpty()) {
                        item { LpSectionHeader(stringResource(R.string.feature_projects_finished)) }
                        items(state.finished, key = { it.project.id }) { ProjectCard(it, state.today, onClick = { onOpenProject(it.project.id) }) }
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectCard(item: ProjectItem, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val project = item.project
    val accent = project.colorArgb?.let(::Color) ?: MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(percentText(item.dashboard.progress), style = MaterialTheme.typography.labelLarge, color = accent)
            }
            LinearProgressIndicator(
                progress = { item.dashboard.progress },
                color = accent,
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
            Text(
                projectSubtitle(item, today),
                style = MaterialTheme.typography.bodySmall,
                color = when (item.dashboard.health) {
                    ScheduleHealth.OVERDUE, ScheduleHealth.BEHIND -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
internal fun projectSubtitle(item: ProjectItem, today: LocalDate): String {
    val project = item.project
    val d = item.dashboard
    val steps = pluralStringResource(R.plurals.feature_projects_steps, d.total, d.done, d.total).takeIf { d.total > 0 }
    val status = statusLabel(project.status).takeIf { project.status != ProjectStatus.ACTIVE }
    val timing = if (project.status.isOpen) {
        when (d.health) {
            ScheduleHealth.BEHIND -> stringResource(R.string.feature_projects_health_behind)
            else -> project.daysLeft(today)?.let { daysLeftText(it) }
        }
    } else {
        null
    }
    return listOfNotNull(status, steps, timing).joinToString(" · ").ifEmpty { stringResource(R.string.feature_projects_no_steps) }
}

@Composable
internal fun statusLabel(status: ProjectStatus): String = stringResource(
    when (status) {
        ProjectStatus.PLANNING -> R.string.feature_projects_status_planning
        ProjectStatus.ACTIVE -> R.string.feature_projects_status_active
        ProjectStatus.ON_HOLD -> R.string.feature_projects_status_on_hold
        ProjectStatus.COMPLETED -> R.string.feature_projects_status_completed
        ProjectStatus.CANCELLED -> R.string.feature_projects_status_cancelled
    },
)

@Composable
internal fun daysLeftText(days: Long): String = when {
    days < 0 -> pluralStringResource(R.plurals.feature_projects_days_overdue, (-days).toInt(), -days)
    days == 0L -> stringResource(R.string.feature_projects_due_today)
    else -> pluralStringResource(R.plurals.feature_projects_days_left, days.toInt(), days)
}

internal fun percentText(fraction: Float): String = "${(fraction * 100).toInt()}%"
