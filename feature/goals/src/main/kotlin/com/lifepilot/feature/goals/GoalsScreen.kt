package com.lifepilot.feature.goals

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
import androidx.compose.material.icons.outlined.Flag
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
import com.lifepilot.domain.model.GoalStatus
import java.time.LocalDate

@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onAddGoal: () -> Unit,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GoalsContent(state, onBack, onOpenGoal, onAddGoal)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsContent(
    state: GoalsUiState?,
    onBack: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onAddGoal: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_goals_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_goals_title)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddGoal,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_goals_new)) },
                modifier = Modifier.testTag("goals_add"),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state == null -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.active.isEmpty() && state.finished.isEmpty() -> LpEmptyState(
                    icon = Icons.Outlined.Flag,
                    title = stringResource(R.string.feature_goals_empty_title),
                    message = stringResource(R.string.feature_goals_empty_body),
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                ) {
                    if (state.active.isEmpty()) {
                        item { Text(stringResource(R.string.feature_goals_no_active), Modifier.padding(vertical = LpSpacing.l)) }
                    }
                    items(state.active, key = { it.goal.id }) { GoalCard(it, state.today, onClick = { onOpenGoal(it.goal.id) }) }
                    if (state.finished.isNotEmpty()) {
                        item { LpSectionHeader(stringResource(R.string.feature_goals_finished)) }
                        items(state.finished, key = { it.goal.id }) { GoalCard(it, state.today, onClick = { onOpenGoal(it.goal.id) }) }
                    }
                }
            }
        }
    }
}

@Composable
fun GoalCard(item: GoalItem, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val goal = item.goal
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    goal.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    percentText(item.progress.fraction),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            LinearProgressIndicator(
                progress = { item.progress.fraction },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
            Text(
                goalSubtitle(item, today),
                style = MaterialTheme.typography.bodySmall,
                color = if (goal.isOverdue(today)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun goalSubtitle(item: GoalItem, today: LocalDate): String {
    val goal = item.goal
    val steps = pluralStringResource(R.plurals.feature_goals_steps, item.progress.total, item.progress.done, item.progress.total)
    val status = when (goal.status) {
        GoalStatus.COMPLETED -> stringResource(R.string.feature_goals_completed)
        GoalStatus.ARCHIVED -> stringResource(R.string.feature_goals_archived)
        GoalStatus.ACTIVE -> goal.daysLeft(today)?.let { daysLeftText(it) }
    }
    return listOfNotNull(steps.takeIf { item.progress.total > 0 }, status).joinToString(" · ")
        .ifEmpty { stringResource(R.string.feature_goals_no_steps) }
}

@Composable
internal fun daysLeftText(days: Long): String = when {
    days < 0 -> pluralStringResource(R.plurals.feature_goals_days_overdue, (-days).toInt(), -days)
    days == 0L -> stringResource(R.string.feature_goals_due_today)
    else -> pluralStringResource(R.plurals.feature_goals_days_left, days.toInt(), days)
}

internal fun percentText(fraction: Float): String = "${(fraction * 100).toInt()}%"
