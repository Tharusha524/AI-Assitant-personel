package com.lifepilot.feature.tasks.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.domain.model.Recurrence
import com.lifepilot.domain.model.RecurrenceFrequency
import com.lifepilot.feature.tasks.R
import java.time.DayOfWeek
import java.time.format.TextStyle

/** Custom repeat: every N days/weeks/months/years, and chosen weekdays for weekly repeats. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepeatDialog(
    initial: RepeatDraft,
    onDismiss: () -> Unit,
    onConfirm: (RepeatDraft) -> Unit,
) {
    var frequency by rememberSaveable { mutableStateOf(initial.frequency) }
    var interval by rememberSaveable { mutableIntStateOf(initial.interval) }
    var days by rememberSaveable { mutableStateOf(initial.days.toSet()) }
    val locale = currentLocale()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_tasks_repeat_custom_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                LpSegmentedChoice(
                    options = RecurrenceFrequency.entries,
                    selected = frequency,
                    onSelect = { frequency = it },
                    label = { unitLabel(it) },
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                    Text(stringResource(R.string.feature_tasks_repeat_every), style = MaterialTheme.typography.bodyLarge)
                    FilledTonalIconButton(onClick = { if (interval > 1) interval-- }, enabled = interval > 1) {
                        Icon(Icons.Outlined.Remove, stringResource(R.string.feature_tasks_less))
                    }
                    Text("$interval", style = MaterialTheme.typography.titleLarge)
                    FilledTonalIconButton(
                        onClick = { if (interval < Recurrence.MAX_INTERVAL) interval++ },
                        enabled = interval < Recurrence.MAX_INTERVAL,
                    ) { Icon(Icons.Outlined.Add, stringResource(R.string.feature_tasks_more)) }
                }
                if (frequency == RecurrenceFrequency.WEEKLY) {
                    Text(stringResource(R.string.feature_tasks_repeat_on), style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                        DayOfWeek.entries.forEach { day ->
                            FilterChip(
                                selected = day.value in days,
                                onClick = { days = if (day.value in days) days - day.value else days + day.value },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    RepeatDraft(
                        frequency = frequency,
                        interval = interval,
                        days = if (frequency == RecurrenceFrequency.WEEKLY) days.sorted() else emptyList(),
                    ),
                )
            }) { Text(stringResource(R.string.feature_tasks_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_tasks_cancel)) } },
    )
}

@Composable
private fun unitLabel(frequency: RecurrenceFrequency): String = when (frequency) {
    RecurrenceFrequency.DAILY -> pluralStringResource(R.plurals.feature_tasks_unit_days, 2)
    RecurrenceFrequency.WEEKLY -> pluralStringResource(R.plurals.feature_tasks_unit_weeks, 2)
    RecurrenceFrequency.MONTHLY -> pluralStringResource(R.plurals.feature_tasks_unit_months, 2)
    RecurrenceFrequency.YEARLY -> pluralStringResource(R.plurals.feature_tasks_unit_years, 2)
}
