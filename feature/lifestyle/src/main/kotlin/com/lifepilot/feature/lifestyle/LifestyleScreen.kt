package com.lifepilot.feature.lifestyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.lifestyle.ExerciseKind
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDraft
import com.lifepilot.domain.lifestyle.MedicationError
import com.lifepilot.domain.model.DayRhythm
import java.time.LocalTime

/** What the screen can do; one object so the content stays testable without a ViewModel. */
data class LifestyleActions(
    val onAddGlass: () -> Unit = {},
    val onUndoGlass: () -> Unit = {},
    val onUpdateSettings: ((LifestyleSettings) -> LifestyleSettings) -> Unit = {},
    val onLogExercise: (ExerciseKind, Int, String) -> Unit = { _, _, _ -> },
    val onDeleteExercise: (Long) -> Unit = {},
    val onSaveSleep: (LocalTime, LocalTime) -> Unit = { _, _ -> },
    val onDeleteSleep: (Long) -> Unit = {},
    val onToggleDose: (Long, LocalTime) -> Unit = { _, _ -> },
    val onSaveMedication: suspend (Long, MedicationDraft) -> List<MedicationError> = { _, _ -> emptyList() },
    val onDeleteMedication: (Long) -> Unit = {},
)

@Composable
fun LifestyleScreen(onBack: () -> Unit, viewModel: LifestyleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifestyleContent(
        state = state,
        onBack = onBack,
        actions = LifestyleActions(
            onAddGlass = viewModel::addGlass,
            onUndoGlass = viewModel::undoGlass,
            onUpdateSettings = viewModel::updateSettings,
            onLogExercise = viewModel::logExercise,
            onDeleteExercise = viewModel::deleteExercise,
            onSaveSleep = viewModel::saveSleep,
            onDeleteSleep = viewModel::deleteSleep,
            onToggleDose = viewModel::toggleDose,
            onSaveMedication = viewModel::saveMedication,
            onDeleteMedication = viewModel::deleteMedication,
        ),
    )
}

private enum class Dialog { WATER_SETTINGS, EXERCISE, EXERCISE_TARGET, SLEEP, BEDTIME, MEDICINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifestyleContent(state: LifestyleUiState?, onBack: () -> Unit, actions: LifestyleActions) {
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    var editingMedicine by rememberSaveable { mutableStateOf(0L) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_lifestyle_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_lifestyle_title)) },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (state == null) {
                CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                return@Box
            }
            val context = LocalContext.current
            val notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
            val anyReminder = state.settings.waterReminderHours != null || state.settings.bedtimeReminderMinutes != null ||
                state.medications.any { it.active }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
                contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, top = LpSpacing.s, bottom = LpSpacing.xxl),
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("lifestyle_list"),
            ) {
                if (anyReminder && !notificationsOn) {
                    item { Notice(stringResource(R.string.feature_lifestyle_notifications_off)) }
                }
                item { WaterCard(state, actions, onSettings = { dialog = Dialog.WATER_SETTINGS }) }
                item { ExerciseCard(state, actions, onLog = { dialog = Dialog.EXERCISE }, onTarget = { dialog = Dialog.EXERCISE_TARGET }) }
                item { SleepCard(state, onLog = { dialog = Dialog.SLEEP }, onReminder = { dialog = Dialog.BEDTIME }) }
                item {
                    MedicineCard(
                        state,
                        actions,
                        onAdd = { editingMedicine = 0L; dialog = Dialog.MEDICINE },
                        onEdit = { editingMedicine = it; dialog = Dialog.MEDICINE },
                    )
                }
            }

            when (dialog) {
                Dialog.WATER_SETTINGS -> WaterSettingsDialog(state.settings, onDismiss = { dialog = null }) { s ->
                    dialog = null
                    actions.onUpdateSettings { s }
                }
                Dialog.EXERCISE -> ExerciseDialog(onDismiss = { dialog = null }) { kind, minutes, note ->
                    dialog = null
                    actions.onLogExercise(kind, minutes, note)
                }
                Dialog.EXERCISE_TARGET -> ChoiceDialog(
                    title = stringResource(R.string.feature_lifestyle_exercise_settings),
                    options = LifestyleSettings.EXERCISE_TARGET_CHOICES,
                    selected = state.settings.exerciseWeeklyMinutes,
                    label = { stringResource(R.string.feature_lifestyle_min, it) },
                    onDismiss = { dialog = null },
                ) { minutes ->
                    dialog = null
                    actions.onUpdateSettings { it.copy(exerciseWeeklyMinutes = minutes) }
                }
                Dialog.SLEEP -> SleepDialog(
                    initialBed = state.lastNight?.bedtime ?: state.prefs.dayRhythm.sleepTime,
                    initialWake = state.lastNight?.wakeTime ?: state.prefs.dayRhythm.wakeTime,
                    is24Hour = state.prefs.timeFormat.is24Hour(),
                    onDismiss = { dialog = null },
                    onDelete = state.lastNight?.let { night -> { dialog = null; actions.onDeleteSleep(night.id) } },
                ) { bed, wake ->
                    dialog = null
                    actions.onSaveSleep(bed, wake)
                }
                Dialog.BEDTIME -> ChoiceDialog(
                    title = stringResource(R.string.feature_lifestyle_bedtime_remind),
                    options = LifestyleSettings.BEDTIME_REMINDER_CHOICES,
                    selected = state.settings.bedtimeReminderMinutes,
                    label = { it?.let { m -> stringResource(R.string.feature_lifestyle_minutes_before, m) } ?: stringResource(R.string.feature_lifestyle_off) },
                    onDismiss = { dialog = null },
                ) { minutes ->
                    dialog = null
                    actions.onUpdateSettings { it.copy(bedtimeReminderMinutes = minutes) }
                }
                Dialog.MEDICINE -> MedicineDialog(
                    existing = state.medications.firstOrNull { it.id == editingMedicine },
                    is24Hour = state.prefs.timeFormat.is24Hour(),
                    onDismiss = { dialog = null },
                    onSave = { draft -> actions.onSaveMedication(editingMedicine, draft).also { if (it.isEmpty()) dialog = null } },
                    onDelete = { id -> dialog = null; actions.onDeleteMedication(id) },
                )
                null -> Unit
            }
        }
    }
}

@Composable
private fun Notice(text: String) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(LpSpacing.m), horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Icon(Icons.Outlined.Info, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
private fun Section(
    icon: ImageVector,
    title: String,
    tag: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(LpSpacing.l), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = LpSpacing.s))
                action?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun SettingsButton(tag: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
        Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.feature_lifestyle_settings))
    }
}

@Composable
private fun WaterCard(state: LifestyleUiState, actions: LifestyleActions, onSettings: () -> Unit) {
    val s = state.settings
    val done = state.waterToday >= s.waterGoalMl
    Section(Icons.Outlined.LocalDrink, stringResource(R.string.feature_lifestyle_water), "lifestyle_water", action = { SettingsButton("lifestyle_water_settings", onSettings) }) {
        Text(
            stringResource(R.string.feature_lifestyle_water_today, state.waterToday, s.waterGoalMl),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag("lifestyle_water_total"),
        )
        LinearProgressIndicator(progress = { (state.waterToday.toFloat() / s.waterGoalMl).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
        if (done) Text(stringResource(R.string.feature_lifestyle_water_done), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        s.waterReminderHours?.let {
            Text(
                stringResource(R.string.feature_lifestyle_water_remind) + " · " + stringResource(R.string.feature_lifestyle_every_hours, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            FilledTonalButton(onClick = actions.onAddGlass, modifier = Modifier.testTag("lifestyle_add_glass")) {
                Text(stringResource(R.string.feature_lifestyle_add_glass, s.glassMl))
            }
            if (state.drinksToday.isNotEmpty()) {
                TextButton(onClick = actions.onUndoGlass, modifier = Modifier.testTag("lifestyle_undo_glass")) {
                    Text(stringResource(R.string.feature_lifestyle_undo))
                }
            }
        }
    }
}

@Composable
private fun ExerciseCard(state: LifestyleUiState, actions: LifestyleActions, onLog: () -> Unit, onTarget: () -> Unit) {
    val target = state.settings.exerciseWeeklyMinutes
    Section(Icons.AutoMirrored.Outlined.DirectionsRun, stringResource(R.string.feature_lifestyle_exercise), "lifestyle_exercise", action = { SettingsButton("lifestyle_exercise_settings", onTarget) }) {
        Text(
            stringResource(R.string.feature_lifestyle_exercise_week, state.weekMinutes, target),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.testTag("lifestyle_exercise_total"),
        )
        LinearProgressIndicator(progress = { (state.weekMinutes.toFloat() / target).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), drawStopIndicator = {})
        state.weekExercise.forEach { session ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("lifestyle_session_${session.id}")) {
                Column(Modifier.weight(1f)) {
                    Text(
                        kindLabel(session.kind) + " · " + stringResource(R.string.feature_lifestyle_min, session.minutes),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val sub = listOf(
                        session.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, currentLocale()),
                        session.note,
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { actions.onDeleteExercise(session.id) }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_lifestyle_delete))
                }
            }
        }
        FilledTonalButton(onClick = onLog, modifier = Modifier.testTag("lifestyle_log_exercise")) { Text(stringResource(R.string.feature_lifestyle_log_exercise)) }
    }
}

@Composable
private fun SleepCard(state: LifestyleUiState, onLog: () -> Unit, onReminder: () -> Unit) {
    val rhythm = state.prefs.dayRhythm
    val is24 = state.prefs.timeFormat.is24Hour()
    val locale = currentLocale()
    Section(Icons.Outlined.Bedtime, stringResource(R.string.feature_lifestyle_sleep), "lifestyle_sleep", action = { SettingsButton("lifestyle_bedtime_settings", onReminder) }) {
        Text(
            stringResource(
                R.string.feature_lifestyle_schedule,
                formatTime(rhythm.sleepTime, is24, locale),
                formatTime(rhythm.wakeTime, is24, locale),
                durationText(DayRhythm.minutesBetween(rhythm.sleepTime, rhythm.wakeTime)),
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(stringResource(R.string.feature_lifestyle_schedule_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            state.lastNight?.let { stringResource(R.string.feature_lifestyle_last_night, durationText(it.minutes)) }
                ?: stringResource(R.string.feature_lifestyle_no_last_night),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("lifestyle_last_night"),
        )
        state.averageSleep?.let { Text(stringResource(R.string.feature_lifestyle_average, durationText(it)), style = MaterialTheme.typography.bodyMedium) }
        Text(
            stringResource(R.string.feature_lifestyle_bedtime_remind) + ": " +
                (state.settings.bedtimeReminderMinutes?.let { stringResource(R.string.feature_lifestyle_minutes_before, it) } ?: stringResource(R.string.feature_lifestyle_off)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = onLog, modifier = Modifier.testTag("lifestyle_log_sleep")) { Text(stringResource(R.string.feature_lifestyle_log_sleep)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicineCard(state: LifestyleUiState, actions: LifestyleActions, onAdd: () -> Unit, onEdit: (Long) -> Unit) {
    val is24 = state.prefs.timeFormat.is24Hour()
    val locale = currentLocale()
    Section(Icons.Outlined.Medication, stringResource(R.string.feature_lifestyle_medicine), "lifestyle_medicine") {
        Text(stringResource(R.string.feature_lifestyle_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.medications.isEmpty()) {
            Text(stringResource(R.string.feature_lifestyle_no_medicine), style = MaterialTheme.typography.bodyMedium)
        }
        state.medications.forEach { med -> MedicineRow(med, state, actions, is24, locale) { onEdit(med.id) } }
        OutlinedButton(onClick = onAdd, modifier = Modifier.testTag("lifestyle_add_medicine")) { Text(stringResource(R.string.feature_lifestyle_add_medicine)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicineRow(med: Medication, state: LifestyleUiState, actions: LifestyleActions, is24: Boolean, locale: java.util.Locale, onEdit: () -> Unit) {
    val taken = med.times.count { (med.id to it) in state.takenToday }
    Column(Modifier.fillMaxWidth().padding(top = LpSpacing.s).testTag("lifestyle_med_${med.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(med.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(
                        med.dose,
                        if (med.active) stringResource(R.string.feature_lifestyle_taken_of, taken, med.times.size) else stringResource(R.string.feature_lifestyle_paused),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.testTag("lifestyle_med_edit_${med.id}")) {
                Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.feature_lifestyle_edit_medicine))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            med.times.forEach { t ->
                FilterChip(
                    selected = (med.id to t) in state.takenToday,
                    onClick = { actions.onToggleDose(med.id, t) },
                    label = { Text(formatTime(t, is24, locale)) },
                    modifier = Modifier.testTag("lifestyle_dose_${med.id}_${t.hour}_${t.minute}"),
                )
            }
        }
    }
}

@Composable
internal fun kindLabel(kind: ExerciseKind): String = stringResource(
    when (kind) {
        ExerciseKind.WALK -> R.string.feature_lifestyle_kind_walk
        ExerciseKind.RUN -> R.string.feature_lifestyle_kind_run
        ExerciseKind.GYM -> R.string.feature_lifestyle_kind_gym
        ExerciseKind.CYCLING -> R.string.feature_lifestyle_kind_cycling
        ExerciseKind.SWIM -> R.string.feature_lifestyle_kind_swim
        ExerciseKind.SPORT -> R.string.feature_lifestyle_kind_sport
        ExerciseKind.YOGA -> R.string.feature_lifestyle_kind_yoga
        ExerciseKind.OTHER -> R.string.feature_lifestyle_kind_other
    },
)

@Composable
internal fun durationText(minutes: Int): String = stringResource(R.string.feature_lifestyle_hours_minutes, minutes / 60, minutes % 60)
