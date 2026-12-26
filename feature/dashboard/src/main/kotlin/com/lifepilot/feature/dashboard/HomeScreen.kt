package com.lifepilot.feature.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.ProgressRing
import com.lifepilot.core.designsystem.component.TaskRow
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.HomeSection
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.Task
import java.time.LocalTime

private const val MAX_LIST_ITEMS = 5

@Composable
fun HomeScreen(
    onOpenTask: (Long) -> Unit,
    onAddTask: () -> Unit,
    onSeeAllTasks: () -> Unit,
    onPlanDay: () -> Unit,
    onAddReminder: () -> Unit,
    growth: HomeGrowthActions = HomeGrowthActions(),
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val completedText = stringResource(R.string.feature_dashboard_completed_snack)
    val addedText = stringResource(R.string.feature_dashboard_added_snack)
    val undoText = stringResource(R.string.feature_dashboard_undo)
    val noteSavedText = stringResource(R.string.feature_dashboard_note_saved)
    val openText = stringResource(R.string.feature_dashboard_open)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshClock() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.Completed -> {
                    val result = snackbar.showSnackbar(completedText.format(event.title), undoText, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoComplete(event.result)
                }
                is HomeEvent.Added -> snackbar.showSnackbar(addedText.format(event.title), duration = SnackbarDuration.Short)
                is HomeEvent.NoteSaved -> {
                    val result = snackbar.showSnackbar(noteSavedText, openText, duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) growth.onOpenNote(event.noteId)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        state?.let {
            HomeContent(
                state = it,
                onOpenTask = onOpenTask,
                onAddTask = onAddTask,
                onSeeAllTasks = onSeeAllTasks,
                onPlanDay = onPlanDay,
                onAddReminder = onAddReminder,
                onToggleDone = viewModel::toggleDone,
                onQuickAdd = viewModel::quickAdd,
                onSectionVisible = viewModel::setSectionVisible,
                growth = growth,
                onHabitDone = viewModel::setHabitDone,
                onQuickNote = viewModel::quickNote,
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun HomeContent(
    state: HomeUiState,
    onOpenTask: (Long) -> Unit,
    onAddTask: () -> Unit,
    onSeeAllTasks: () -> Unit,
    onToggleDone: (Task) -> Unit,
    onQuickAdd: (String) -> Unit,
    onSectionVisible: (HomeSection, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onPlanDay: () -> Unit = {},
    onAddReminder: () -> Unit = {},
    growth: HomeGrowthActions = HomeGrowthActions(),
    onHabitDone: (Long, Boolean) -> Unit = { _, _ -> },
    onQuickNote: (String) -> Unit = {},
) {
    val locale = currentLocale()
    val is24 = state.timeFormat.is24Hour()
    val visible = { section: HomeSection -> section !in state.hiddenSections }
    var showCustomize by rememberSaveable { mutableStateOf(false) }
    var showQuickNote by rememberSaveable { mutableStateOf(false) }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = LpSpacing.l)
                .testTag("home_list"),
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = LpSpacing.xl, bottom = LpSpacing.s)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            formatLongDate(state.today, locale),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            stringResource(state.greeting.textRes()),
                            style = MaterialTheme.typography.headlineLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    IconButton(onClick = { showCustomize = true }) {
                        Icon(Icons.Outlined.Tune, stringResource(R.string.feature_dashboard_customize))
                    }
                }
            }

            if (visible(HomeSection.PROGRESS)) {
                item(key = "progress") { ProgressCard(state) }
            }

            item(key = "quick_add") { QuickAdd(onQuickAdd = onQuickAdd, onAddTask = onAddTask) }
            item(key = "quick_actions") {
                // Scrolls sideways when the chips do not fit (small phones, large text).
                Row(
                    horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    AssistChip(
                        onClick = growth.onAskAssistant,
                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_ask_ai)) },
                        modifier = Modifier.testTag("home_ask_ai"),
                    )
                    AssistChip(
                        onClick = onPlanDay,
                        leadingIcon = { Icon(Icons.Outlined.EditCalendar, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_plan_day)) },
                        modifier = Modifier.testTag("home_plan_day"),
                    )
                    AssistChip(
                        onClick = onAddReminder,
                        leadingIcon = { Icon(Icons.Outlined.NotificationsNone, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_reminder)) },
                        modifier = Modifier.testTag("home_reminder"),
                    )
                    AssistChip(
                        onClick = { showQuickNote = true },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.StickyNote2, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_note)) },
                        modifier = Modifier.testTag("home_note"),
                    )
                    AssistChip(
                        onClick = growth.onStartFocus,
                        leadingIcon = { Icon(Icons.Outlined.Timer, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_focus)) },
                        modifier = Modifier.testTag("home_focus"),
                    )
                    AssistChip(
                        onClick = growth.onAddHabit,
                        leadingIcon = { Icon(Icons.Outlined.EventRepeat, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_habit)) },
                        modifier = Modifier.testTag("home_habit"),
                    )
                    AssistChip(
                        onClick = growth.onAddGoal,
                        leadingIcon = { Icon(Icons.Outlined.Flag, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(R.string.feature_dashboard_goal)) },
                        modifier = Modifier.testTag("home_goal"),
                    )
                }
            }

            if (visible(HomeSection.TODAY)) {
                item(key = "today_header") {
                    SectionHeader(
                        title = stringResource(R.string.feature_dashboard_today),
                        actionLabel = stringResource(R.string.feature_dashboard_see_all),
                        onAction = onSeeAllTasks,
                    )
                }
                if (state.summary.dueToday.isEmpty()) {
                    item(key = "today_empty") {
                        Hint(
                            stringResource(
                                if (state.summary.completedToday > 0) R.string.feature_dashboard_today_all_done
                                else R.string.feature_dashboard_today_empty,
                            ),
                        )
                    }
                } else {
                    items(state.summary.dueToday.take(MAX_LIST_ITEMS), key = { "today_${it.id}" }) { task ->
                        TaskRow(task, state.today, state.now, is24, { onToggleDone(task) }, { onOpenTask(task.id) }, Modifier.animateItem())
                    }
                    val more = state.summary.dueToday.size - MAX_LIST_ITEMS
                    if (more > 0) item(key = "today_more") { Hint(stringResource(R.string.feature_dashboard_and_more, more)) }
                }
            }

            if (visible(HomeSection.UPCOMING)) {
                item(key = "upcoming_header") { SectionHeader(stringResource(R.string.feature_dashboard_upcoming)) }
                if (state.summary.upcoming.isEmpty()) {
                    item(key = "upcoming_empty") { Hint(stringResource(R.string.feature_dashboard_upcoming_empty)) }
                } else {
                    items(state.summary.upcoming.take(MAX_LIST_ITEMS), key = { "up_${it.id}" }) { task ->
                        TaskRow(task, state.today, state.now, is24, { onToggleDone(task) }, { onOpenTask(task.id) }, Modifier.animateItem())
                    }
                }
            }

            if (visible(HomeSection.HABITS)) {
                item(key = "habits_header") {
                    SectionHeader(
                        title = stringResource(R.string.feature_dashboard_section_habits),
                        actionLabel = stringResource(if (state.noHabits) R.string.feature_dashboard_add else R.string.feature_dashboard_see_all),
                        onAction = if (state.noHabits) growth.onAddHabit else growth.onOpenHabits,
                    )
                }
                when {
                    state.noHabits -> item(key = "habits_empty") { Hint(stringResource(R.string.feature_dashboard_habits_empty)) }
                    state.habits.isEmpty() -> item(key = "habits_none_today") { Hint(stringResource(R.string.feature_dashboard_habits_none_today)) }
                    else -> items(state.habits, key = { "habit_${it.id}" }) { habit ->
                        HabitRow(habit, onToggle = { onHabitDone(habit.id, !habit.doneToday) }, onClick = growth.onOpenHabits, Modifier.animateItem())
                    }
                }
            }

            if (visible(HomeSection.GOALS)) {
                item(key = "goals_header") {
                    SectionHeader(
                        title = stringResource(R.string.feature_dashboard_section_goals),
                        actionLabel = stringResource(if (state.goals.isEmpty()) R.string.feature_dashboard_add else R.string.feature_dashboard_see_all),
                        onAction = if (state.goals.isEmpty()) growth.onAddGoal else growth.onOpenGoals,
                    )
                }
                if (state.goals.isEmpty()) {
                    item(key = "goals_empty") { Hint(stringResource(R.string.feature_dashboard_goals_empty)) }
                } else {
                    items(state.goals.take(MAX_GOALS), key = { "goal_${it.id}" }) { goal ->
                        GoalRow(goal, onClick = { growth.onOpenGoal(goal.id) }, Modifier.animateItem())
                    }
                }
            }

            if (visible(HomeSection.DAY_RHYTHM)) {
                item(key = "rhythm") { RhythmCard(state, is24) }
            }
        }
    }

    if (showQuickNote) {
        QuickNoteDialog(
            onSave = { text ->
                showQuickNote = false
                onQuickNote(text)
            },
            onDismiss = { showQuickNote = false },
        )
    }
    if (showCustomize) {
        AlertDialog(
            onDismissRequest = { showCustomize = false },
            title = { Text(stringResource(R.string.feature_dashboard_customize)) },
            text = {
                Column {
                    HomeSection.entries.forEach { section ->
                        // The whole row toggles, not just the small checkbox.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = visible(section),
                                    role = Role.Checkbox,
                                    onValueChange = { onSectionVisible(section, it) },
                                ),
                        ) {
                            Checkbox(checked = visible(section), onCheckedChange = null)
                            Text(stringResource(section.labelRes()), Modifier.padding(start = LpSpacing.s))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCustomize = false }) { Text(stringResource(R.string.feature_dashboard_done)) } },
        )
    }
}

@Composable
private fun ProgressCard(state: HomeUiState) {
    val s = state.summary
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.xl),
            modifier = Modifier.fillMaxWidth().padding(LpSpacing.xl),
        ) {
            ProgressRing(
                progress = s.progress,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
                progressColor = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    "${(s.progress * 100).toInt()}%",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                Text(
                    if (s.plannedToday == 0) stringResource(R.string.feature_dashboard_progress_empty)
                    else stringResource(R.string.feature_dashboard_progress, s.completedToday, s.plannedToday),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    pluralStringResource(R.plurals.feature_dashboard_open_count, s.openCount, s.openCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (s.overdueCount > 0) {
                    Text(
                        stringResource(R.string.feature_dashboard_overdue_count, s.overdueCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAdd(onQuickAdd: (String) -> Unit, onAddTask: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit = {
        onQuickAdd(text)
        text = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(stringResource(R.string.feature_dashboard_quick_add)) },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = {
                if (text.isNotBlank()) {
                    IconButton(onClick = submit) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, stringResource(R.string.feature_dashboard_quick_add_send))
                    }
                }
            },
            modifier = Modifier.weight(1f).testTag("home_quick_add"),
        )
        FilledTonalButton(onClick = onAddTask) {
            Icon(Icons.Outlined.Add, null)
            Text(stringResource(R.string.feature_dashboard_add_task), Modifier.padding(start = LpSpacing.xs))
        }
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = LpSpacing.m)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RhythmCard(state: HomeUiState, is24: Boolean) {
    val locale = currentLocale()
    fun time(t: LocalTime) = formatTime(t, is24, locale)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(top = LpSpacing.m),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.m), modifier = Modifier.padding(LpSpacing.xl)) {
            Text(stringResource(R.string.feature_dashboard_your_day), style = MaterialTheme.typography.titleMedium)
            RhythmRow(Icons.Outlined.WbSunny, stringResource(R.string.feature_dashboard_wake_up), time(state.rhythm.wakeTime))
            RhythmRow(
                Icons.Outlined.WorkOutline,
                stringResource(R.string.feature_dashboard_work),
                stringResource(R.string.feature_dashboard_range, time(state.rhythm.workStart), time(state.rhythm.workEnd)),
            )
            RhythmRow(Icons.Outlined.Bedtime, stringResource(R.string.feature_dashboard_sleep), time(state.rhythm.sleepTime))
        }
    }
}

@Composable
private fun RhythmRow(icon: ImageVector, label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

private fun Greeting.textRes(): Int = when (this) {
    Greeting.MORNING -> R.string.feature_dashboard_good_morning
    Greeting.AFTERNOON -> R.string.feature_dashboard_good_afternoon
    Greeting.EVENING -> R.string.feature_dashboard_good_evening
    Greeting.NIGHT -> R.string.feature_dashboard_good_night
}

private fun HomeSection.labelRes(): Int = when (this) {
    HomeSection.PROGRESS -> R.string.feature_dashboard_section_progress
    HomeSection.TODAY -> R.string.feature_dashboard_today
    HomeSection.UPCOMING -> R.string.feature_dashboard_upcoming
    HomeSection.HABITS -> R.string.feature_dashboard_section_habits
    HomeSection.GOALS -> R.string.feature_dashboard_section_goals
    HomeSection.DAY_RHYTHM -> R.string.feature_dashboard_your_day
}

/**
 * Where Home's habit, goal, focus, note and assistant actions lead. The app wires them; this
 * module does not depend on those screens.
 */
data class HomeGrowthActions(
    val onStartFocus: () -> Unit = {},
    val onOpenHabits: () -> Unit = {},
    val onAddHabit: () -> Unit = {},
    val onOpenGoals: () -> Unit = {},
    val onOpenGoal: (Long) -> Unit = {},
    val onAddGoal: () -> Unit = {},
    val onOpenNote: (Long) -> Unit = {},
    val onAskAssistant: () -> Unit = {},
)

/** Two taps from Home to a saved idea: type and save, no other screen. */
@Composable
private fun QuickNoteDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_dashboard_quick_note_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(NoteDraft.MAX_BODY) },
                placeholder = { Text(stringResource(R.string.feature_dashboard_quick_note_hint)) },
                minLines = 3,
                maxLines = 8,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("home_note_field"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("home_note_save"),
            ) { Text(stringResource(R.string.feature_dashboard_save_note)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_dashboard_cancel_note)) } },
    )
}

private const val MAX_GOALS = 3

@Composable
private fun HabitRow(habit: HomeHabit, onToggle: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = LpSpacing.l, end = LpSpacing.s)) {
            Column(Modifier.weight(1f).padding(vertical = LpSpacing.m)) {
                Text(habit.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (habit.streak > 0) {
                    Text(
                        pluralStringResource(R.plurals.feature_dashboard_habit_streak, habit.streak, habit.streak),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val label = stringResource(if (habit.doneToday) R.string.feature_dashboard_habit_undo else R.string.feature_dashboard_habit_mark)
            FilledIconToggleButton(
                checked = habit.doneToday,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("home_habit_${habit.id}").semantics { contentDescription = label },
            ) { Icon(Icons.Outlined.Check, contentDescription = null) }
        }
    }
}

@Composable
private fun GoalRow(goal: HomeGoal, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(goal.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${(goal.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(progress = { goal.progress }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
            goal.daysLeft?.let { days ->
                Text(
                    when {
                        days < 0 -> pluralStringResource(R.plurals.feature_dashboard_goal_overdue, (-days).toInt(), -days)
                        else -> pluralStringResource(R.plurals.feature_dashboard_goal_days_left, days.toInt(), days)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (days < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
