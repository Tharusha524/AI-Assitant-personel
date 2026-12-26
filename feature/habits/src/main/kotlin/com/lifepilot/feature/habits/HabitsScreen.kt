package com.lifepilot.feature.habits

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitSchedule
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
fun HabitsScreen(
    onBack: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onAddHabit: () -> Unit,
    viewModel: HabitsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshClock()
        onPauseOrDispose {}
    }
    HabitsContent(state, onBack, onOpenHabit, onAddHabit, onSetDone = viewModel::setDone)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsContent(
    state: HabitsUiState?,
    onBack: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onAddHabit: () -> Unit,
    onSetDone: (Habit, LocalDate, Boolean) -> Unit,
) {
    var showArchived by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_habits_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_habits_title)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddHabit,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_habits_new)) },
                modifier = Modifier.testTag("habits_add"),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state == null -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.active.isEmpty() && state.archived.isEmpty() -> LpEmptyState(
                    icon = Icons.Outlined.EventRepeat,
                    title = stringResource(R.string.feature_habits_empty_title),
                    message = stringResource(R.string.feature_habits_empty_body),
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                ) {
                    items(state.active, key = { it.habit.id }) { item ->
                        HabitCard(item, state.recentDays, state.today, onClick = { onOpenHabit(item.habit.id) }, onSetDone = onSetDone)
                    }
                    if (state.archived.isNotEmpty()) {
                        item {
                            TextButton(onClick = { showArchived = !showArchived }, modifier = Modifier.padding(top = LpSpacing.m)) {
                                Text(
                                    if (showArchived) {
                                        stringResource(R.string.feature_habits_hide_archived)
                                    } else {
                                        pluralStringResource(R.plurals.feature_habits_show_archived, state.archived.size, state.archived.size)
                                    },
                                )
                            }
                        }
                        if (showArchived) {
                            items(state.archived, key = { it.habit.id }) { item ->
                                HabitCard(item, state.recentDays, state.today, onClick = { onOpenHabit(item.habit.id) }, onSetDone = onSetDone)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HabitCard(
    item: HabitItem,
    recentDays: List<LocalDate>,
    today: LocalDate,
    onClick: () -> Unit,
    onSetDone: (Habit, LocalDate, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val habit = item.habit
    val stats = item.stats
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth().testTag("habit_${habit.id}"),
    ) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                    Text(habit.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        habitSubtitle(item),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!habit.archived) TodayCheck(item, today, onSetDone)
            }
            if (!habit.archived) WeekStrip(habit, recentDays, today, onSetDone)
        }
    }
}

/** The big check button for today. */
@Composable
private fun TodayCheck(item: HabitItem, today: LocalDate, onSetDone: (Habit, LocalDate, Boolean) -> Unit) {
    val done = item.stats.doneToday
    val label = stringResource(if (done) R.string.feature_habits_done_today else R.string.feature_habits_mark_today)
    FilledIconToggleButton(
        checked = done,
        onCheckedChange = { onSetDone(item.habit, today, it) },
        modifier = Modifier
            .size(48.dp)
            .testTag("habit_today_${item.habit.id}")
            .semantics { contentDescription = label },
    ) {
        Icon(Icons.Outlined.Check, contentDescription = null)
    }
}

/** The last seven days; tap a day to fix a forgotten check-in. */
@Composable
private fun WeekStrip(habit: Habit, days: List<LocalDate>, today: LocalDate, onSetDone: (Habit, LocalDate, Boolean) -> Unit) {
    val locale = currentLocale()
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        days.forEach { day ->
            val done = day in habit.checks
            val scheduled = habit.schedule.isScheduledOn(day)
            val dayName = day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            val state = stringResource(if (done) R.string.feature_habits_state_done else R.string.feature_habits_state_not_done)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    onClick = { onSetDone(habit, day, !done) },
                    shape = CircleShape,
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = if (done) null else BorderStroke(
                        1.dp,
                        if (scheduled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .padding(top = LpSpacing.xs)
                        .size(32.dp)
                        .semantics {
                            contentDescription = dayName
                            stateDescription = state
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (done) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                        else Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun habitSubtitle(item: HabitItem): String {
    val stats = item.stats
    val parts = buildList {
        add(scheduleSummary(item.habit.schedule, stats.doneThisWeek))
        if (stats.currentStreak > 0) add(pluralStringResource(R.plurals.feature_habits_streak, stats.currentStreak, stats.currentStreak))
        if (item.habit.archived) add(stringResource(R.string.feature_habits_archived))
    }
    return parts.joinToString(" · ")
}

@Composable
internal fun scheduleSummary(schedule: HabitSchedule, doneThisWeek: Int): String {
    val locale = currentLocale()
    return when (schedule.frequency) {
        HabitFrequency.DAILY -> stringResource(R.string.feature_habits_every_day)
        HabitFrequency.WEEKDAYS -> schedule.days.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
        HabitFrequency.TIMES_PER_WEEK -> stringResource(R.string.feature_habits_week_progress, doneThisWeek, schedule.timesPerWeek)
    }
}
