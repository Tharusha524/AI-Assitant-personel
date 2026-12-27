package com.lifepilot.feature.lifestyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.component.LpTimeField
import com.lifepilot.core.designsystem.component.LpTimePickerDialog
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.domain.lifestyle.ExerciseKind
import com.lifepilot.domain.lifestyle.LifestyleLimits
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDraft
import com.lifepilot.domain.lifestyle.MedicationError
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import kotlinx.coroutines.launch
import java.time.LocalTime

@Composable
private fun DialogLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = LpSpacing.s))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, selected: T, tag: String, onSelect: (T) -> Unit, label: @Composable (T) -> String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        options.forEachIndexed { i, option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) }, modifier = Modifier.testTag("${tag}_$i"))
        }
    }
}

@Composable
internal fun WaterSettingsDialog(settings: LifestyleSettings, onDismiss: () -> Unit, onSave: (LifestyleSettings) -> Unit) {
    var goal by rememberSaveable { mutableStateOf(settings.waterGoalMl) }
    var glass by rememberSaveable { mutableStateOf(settings.glassMl) }
    var remind by rememberSaveable { mutableStateOf(settings.waterReminderHours) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_lifestyle_water_settings)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                DialogLabel(stringResource(R.string.feature_lifestyle_daily_goal))
                Chips((LifestyleSettings.WATER_GOAL_CHOICES + goal).distinct().sorted(), goal, "water_goal", { goal = it }) { stringResource(R.string.feature_lifestyle_ml, it) }
                DialogLabel(stringResource(R.string.feature_lifestyle_glass_size))
                Chips((LifestyleSettings.GLASS_CHOICES + glass).distinct().sorted(), glass, "water_glass", { glass = it }) { stringResource(R.string.feature_lifestyle_ml, it) }
                DialogLabel(stringResource(R.string.feature_lifestyle_water_remind))
                Chips(LifestyleSettings.WATER_REMINDER_CHOICES, remind, "water_remind", { remind = it }) {
                    it?.let { h -> stringResource(R.string.feature_lifestyle_every_hours, h) } ?: stringResource(R.string.feature_lifestyle_off)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(settings.copy(waterGoalMl = goal, glassMl = glass, waterReminderHours = remind)) }, modifier = Modifier.testTag("water_settings_save")) {
                Text(stringResource(R.string.feature_lifestyle_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_lifestyle_cancel)) } },
    )
}

@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { i, option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onPick(option) })
                            .testTag("choice_$i"),
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Text(label(option), Modifier.padding(start = LpSpacing.m))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_lifestyle_cancel)) } },
    )
}

@Composable
internal fun ExerciseDialog(onDismiss: () -> Unit, onSave: (ExerciseKind, Int, String) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(ExerciseKind.WALK) }
    var minutesText by rememberSaveable { mutableStateOf("30") }
    var note by rememberSaveable { mutableStateOf("") }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    val minutes = minutesText.toIntOrNull()?.takeIf { it in 1..LifestyleLimits.MAX_EXERCISE_MINUTES }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_lifestyle_log_exercise)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Chips(ExerciseKind.entries, kind, "exercise_kind", { kind = it }) { kindLabel(it) }
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { t -> minutesText = t.filter { it.isDigit() }.take(3) },
                    label = { Text(stringResource(R.string.feature_lifestyle_minutes)) },
                    singleLine = true,
                    isError = showErrors && minutes == null,
                    supportingText = if (showErrors && minutes == null) { { Text(stringResource(R.string.feature_lifestyle_error_minutes)) } } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("exercise_minutes"),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(LifestyleLimits.MAX_NOTE) },
                    label = { Text(stringResource(R.string.feature_lifestyle_note)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("exercise_note"),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (minutes == null) showErrors = true else onSave(kind, minutes, note) }, modifier = Modifier.testTag("exercise_save")) {
                Text(stringResource(R.string.feature_lifestyle_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_lifestyle_cancel)) } },
    )
}

@Composable
internal fun SleepDialog(
    initialBed: LocalTime,
    initialWake: LocalTime,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    /** Set when last night is already logged. */
    onDelete: (() -> Unit)? = null,
    onSave: (LocalTime, LocalTime) -> Unit,
) {
    var bedMinute by rememberSaveable { mutableStateOf(initialBed.toMinuteOfDay()) }
    var wakeMinute by rememberSaveable { mutableStateOf(initialWake.toMinuteOfDay()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_lifestyle_log_sleep)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                LpTimeField(
                    label = stringResource(R.string.feature_lifestyle_went_to_bed),
                    time = minuteOfDayToLocalTime(bedMinute),
                    is24Hour = is24Hour,
                    onTimeChange = { bedMinute = it.toMinuteOfDay() },
                    modifier = Modifier.fillMaxWidth().testTag("sleep_bed"),
                )
                LpTimeField(
                    label = stringResource(R.string.feature_lifestyle_woke_up),
                    time = minuteOfDayToLocalTime(wakeMinute),
                    is24Hour = is24Hour,
                    onTimeChange = { wakeMinute = it.toMinuteOfDay() },
                    modifier = Modifier.fillMaxWidth().testTag("sleep_wake"),
                )
                Text(
                    durationText(com.lifepilot.domain.model.DayRhythm.minutesBetween(minuteOfDayToLocalTime(bedMinute), minuteOfDayToLocalTime(wakeMinute))),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(minuteOfDayToLocalTime(bedMinute), minuteOfDayToLocalTime(wakeMinute)) },
                enabled = bedMinute != wakeMinute,
                modifier = Modifier.testTag("sleep_save"),
            ) { Text(stringResource(R.string.feature_lifestyle_save)) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete, modifier = Modifier.testTag("sleep_delete")) {
                        Text(stringResource(R.string.feature_lifestyle_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_lifestyle_cancel)) }
            }
        },
    )
}

/** Adds a medicine ([existing] null) or edits one. [onSave] returns the problems, if any. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MedicineDialog(
    existing: Medication?,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onSave: suspend (MedicationDraft) -> List<MedicationError>,
    onDelete: (Long) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var dose by rememberSaveable { mutableStateOf(existing?.dose ?: "") }
    var minutes by rememberSaveable { mutableStateOf(existing?.times?.map { it.toMinuteOfDay() } ?: listOf(8 * 60)) }
    var active by rememberSaveable { mutableStateOf(existing?.active ?: true) }
    var errors by rememberSaveable { mutableStateOf(emptyList<MedicationError>()) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val locale = currentLocale()

    if (pickTime) {
        LpTimePickerDialog(
            title = stringResource(R.string.feature_lifestyle_add_time),
            initial = LocalTime.of(20, 0),
            is24Hour = is24Hour,
            onDismiss = { pickTime = false },
            onConfirm = { t ->
                pickTime = false
                minutes = (minutes + t.toMinuteOfDay()).distinct().sorted()
            },
        )
        return
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_lifestyle_delete_medicine, existing.name)) },
            text = { Text(stringResource(R.string.feature_lifestyle_delete_medicine_body)) },
            confirmButton = {
                TextButton(onClick = { onDelete(existing.id) }, modifier = Modifier.testTag("medicine_delete_confirm")) {
                    Text(stringResource(R.string.feature_lifestyle_delete))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_lifestyle_cancel)) } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.feature_lifestyle_add_medicine else R.string.feature_lifestyle_edit_medicine)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(LifestyleLimits.MAX_NAME) },
                    label = { Text(stringResource(R.string.feature_lifestyle_medicine_name)) },
                    singleLine = true,
                    isError = MedicationError.NAME_BLANK in errors,
                    supportingText = if (MedicationError.NAME_BLANK in errors) { { Text(stringResource(R.string.feature_lifestyle_error_name)) } } else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().testTag("medicine_name"),
                )
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = it.take(LifestyleLimits.MAX_DOSE) },
                    label = { Text(stringResource(R.string.feature_lifestyle_dose)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("medicine_dose"),
                )
                DialogLabel(stringResource(R.string.feature_lifestyle_times))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                    minutes.forEach { m ->
                        val text = formatTime(minuteOfDayToLocalTime(m), is24Hour, locale)
                        InputChip(
                            selected = true,
                            onClick = { minutes = minutes - m },
                            label = { Text(text) },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_lifestyle_remove_time, text)) },
                        )
                    }
                    if (minutes.size < LifestyleLimits.MAX_TIMES) {
                        FilterChip(
                            selected = false,
                            onClick = { pickTime = true },
                            leadingIcon = { Icon(Icons.Outlined.Add, null) },
                            label = { Text(stringResource(R.string.feature_lifestyle_add_time)) },
                            modifier = Modifier.testTag("medicine_add_time"),
                        )
                    }
                }
                if (MedicationError.NO_TIMES in errors || MedicationError.TOO_MANY_TIMES in errors) {
                    Text(stringResource(R.string.feature_lifestyle_error_times), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.feature_lifestyle_active), Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it }, modifier = Modifier.testTag("medicine_active"))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch { errors = onSave(MedicationDraft(name, dose, minutes.map(::minuteOfDayToLocalTime), active)) }
                },
                modifier = Modifier.testTag("medicine_save"),
            ) { Text(stringResource(R.string.feature_lifestyle_save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("medicine_delete")) {
                        Text(stringResource(R.string.feature_lifestyle_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_lifestyle_cancel)) }
            }
        },
    )
}
