package com.lifepilot.feature.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.Task
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun CalendarScreen(
    onOpenTask: (Long) -> Unit,
    onAddTask: (LocalDate) -> Unit,
    onPlanDay: (LocalDate) -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val completedText = stringResource(R.string.feature_calendar_completed)
    val undoText = stringResource(R.string.feature_calendar_undo)

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshClock()
        onPauseOrDispose {}
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CalendarEvent.Completed -> {
                    val result = snackbar.showSnackbar(completedText.format(event.title), undoText, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoComplete(event.result)
                }
            }
        }
    }

    val current = state ?: return
    CalendarContent(
        state = current,
        snackbar = snackbar,
        onMode = viewModel::setMode,
        onPrevious = viewModel::previous,
        onNext = viewModel::next,
        onToday = viewModel::goToToday,
        onSelect = viewModel::select,
        onOpenDay = viewModel::openDay,
        onOpenTask = onOpenTask,
        onToggleDone = viewModel::toggleDone,
        onAddTask = { onAddTask(if (current.mode == CalendarMode.AGENDA) current.today else current.selected) },
        onPlanDay = { onPlanDay(maxOf(current.selected, current.today)) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarContent(
    state: CalendarUiState,
    snackbar: SnackbarHostState,
    onMode: (CalendarMode) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpenTask: (Long) -> Unit,
    onToggleDone: (Task) -> Unit,
    onAddTask: () -> Unit,
    onPlanDay: () -> Unit,
) {
    val is24 = state.timeFormat.is24Hour()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_calendar_title)) },
                actions = {
                    IconButton(onClick = onPlanDay, modifier = Modifier.testTag("calendar_plan")) {
                        Icon(Icons.Outlined.EditCalendar, contentDescription = stringResource(R.string.feature_calendar_plan_day))
                    }
                    IconButton(onClick = onToday) {
                        Icon(Icons.Outlined.Today, contentDescription = stringResource(R.string.feature_calendar_today))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTask,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_calendar_add_task)) },
                modifier = Modifier.testTag("calendar_add"),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                LpSegmentedChoice(
                    options = CalendarMode.entries,
                    selected = state.mode,
                    onSelect = onMode,
                    label = { it.label() },
                    modifier = Modifier.padding(horizontal = LpSpacing.l),
                )
                if (state.mode != CalendarMode.AGENDA) {
                    RangeHeader(state, onPrevious, onNext)
                }
                when (state.mode) {
                    CalendarMode.MONTH -> MonthView(state, is24, onSelect, onOpenDay, onOpenTask, onToggleDone)
                    CalendarMode.WEEK -> WeekView(state, is24, onSelect, onOpenDay, onOpenTask, onToggleDone)
                    CalendarMode.DAY -> DayView(state, is24, onOpenTask, onToggleDone)
                    CalendarMode.AGENDA -> AgendaView(state, is24, onOpenTask, onToggleDone)
                }
            }
        }
    }
}

@Composable
private fun RangeHeader(state: CalendarUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    val locale = currentLocale()
    val label = when (state.mode) {
        CalendarMode.DAY -> state.selected.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
        CalendarMode.WEEK -> {
            val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            "${state.from.format(fmt)} – ${state.to.format(fmt)}"
        }
        CalendarMode.MONTH -> state.selected.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
        CalendarMode.AGENDA -> ""
    }
    val (previousLabel, nextLabel) = when (state.mode) {
        CalendarMode.DAY -> R.string.feature_calendar_previous_day to R.string.feature_calendar_next_day
        CalendarMode.WEEK -> R.string.feature_calendar_previous_week to R.string.feature_calendar_next_week
        else -> R.string.feature_calendar_previous_month to R.string.feature_calendar_next_month
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.xs),
    ) {
        IconButton(onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = stringResource(previousLabel))
        }
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).testTag("calendar_range"),
        )
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(nextLabel))
        }
    }
}

@Composable
private fun CalendarMode.label(): String = stringResource(
    when (this) {
        CalendarMode.DAY -> R.string.feature_calendar_mode_day
        CalendarMode.WEEK -> R.string.feature_calendar_mode_week
        CalendarMode.MONTH -> R.string.feature_calendar_mode_month
        CalendarMode.AGENDA -> R.string.feature_calendar_mode_agenda
    },
)
