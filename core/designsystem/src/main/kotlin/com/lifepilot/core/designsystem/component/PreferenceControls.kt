package com.lifepilot.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.R
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.theme.swatch
import com.lifepilot.domain.model.AccentColor
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.DayRhythmIssue
import com.lifepilot.domain.model.SchedulingStrategy
import com.lifepilot.domain.model.ThemeMode
import com.lifepilot.domain.model.TimeFormat

@Composable
fun ThemeMode.label(): String = stringResource(
    when (this) {
        ThemeMode.SYSTEM -> R.string.core_designsystem_theme_system
        ThemeMode.LIGHT -> R.string.core_designsystem_theme_light
        ThemeMode.DARK -> R.string.core_designsystem_theme_dark
    },
)

@Composable
fun TimeFormat.label(): String = stringResource(
    when (this) {
        TimeFormat.SYSTEM -> R.string.core_designsystem_time_format_system
        TimeFormat.TWELVE_HOUR -> R.string.core_designsystem_time_format_12
        TimeFormat.TWENTY_FOUR_HOUR -> R.string.core_designsystem_time_format_24
    },
)

@Composable
fun SchedulingStrategy.label(): String = stringResource(
    when (this) {
        SchedulingStrategy.PRIORITY -> R.string.core_designsystem_strategy_priority
        SchedulingStrategy.DEADLINE -> R.string.core_designsystem_strategy_deadline
        SchedulingStrategy.BALANCED -> R.string.core_designsystem_strategy_balanced
    },
)

@Composable
fun SchedulingStrategy.description(): String = stringResource(
    when (this) {
        SchedulingStrategy.PRIORITY -> R.string.core_designsystem_strategy_priority_desc
        SchedulingStrategy.DEADLINE -> R.string.core_designsystem_strategy_deadline_desc
        SchedulingStrategy.BALANCED -> R.string.core_designsystem_strategy_balanced_desc
    },
)

@Composable
fun AccentColor.label(): String = stringResource(
    when (this) {
        AccentColor.PILOT_BLUE -> R.string.core_designsystem_accent_blue
        AccentColor.TEAL -> R.string.core_designsystem_accent_teal
        AccentColor.VIOLET -> R.string.core_designsystem_accent_violet
        AccentColor.CORAL -> R.string.core_designsystem_accent_coral
        AccentColor.FOREST -> R.string.core_designsystem_accent_forest
    },
)

@Composable
fun reminderLabel(minutes: Int?): String =
    if (minutes == null) {
        stringResource(R.string.core_designsystem_reminder_none)
    } else {
        stringResource(R.string.core_designsystem_minutes_short, minutes)
    }

/** Round colour swatches; the chosen one shows a check mark. */
@Composable
fun LpAccentPicker(
    selected: AccentColor,
    onSelect: (AccentColor) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
        modifier = modifier.selectableGroup(),
    ) {
        AccentColor.entries.forEach { accent ->
            val isSelected = accent == selected
            val name = accent.label()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .border(
                        width = if (isSelected) 3.dp else 0.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        shape = CircleShape,
                    )
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(accent) })
                    .semantics { contentDescription = name },
            ) {
                Surface(shape = CircleShape, color = accent.swatch(), modifier = Modifier.size(38.dp)) {
                    if (isSelected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/** Edits wake, sleep and work times, and explains any problem with them. */
@Composable
fun DayRhythmEditor(
    rhythm: DayRhythm,
    is24Hour: Boolean,
    onChange: (DayRhythm) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
        Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            LpTimeField(
                label = stringResource(R.string.core_designsystem_wake_up),
                time = rhythm.wakeTime,
                is24Hour = is24Hour,
                onTimeChange = { onChange(rhythm.copy(wakeTime = it)) },
                modifier = Modifier.weight(1f),
            )
            LpTimeField(
                label = stringResource(R.string.core_designsystem_sleep),
                time = rhythm.sleepTime,
                is24Hour = is24Hour,
                onTimeChange = { onChange(rhythm.copy(sleepTime = it)) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
            LpTimeField(
                label = stringResource(R.string.core_designsystem_work_start),
                time = rhythm.workStart,
                is24Hour = is24Hour,
                onTimeChange = { onChange(rhythm.copy(workStart = it)) },
                modifier = Modifier.weight(1f),
            )
            LpTimeField(
                label = stringResource(R.string.core_designsystem_work_end),
                time = rhythm.workEnd,
                is24Hour = is24Hour,
                onTimeChange = { onChange(rhythm.copy(workEnd = it)) },
                modifier = Modifier.weight(1f),
            )
        }
        rhythm.issues().forEach { issue ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    issue.message(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DayRhythmIssue.message(): String = stringResource(
    when (this) {
        DayRhythmIssue.WAKE_EQUALS_SLEEP -> R.string.core_designsystem_issue_wake_equals_sleep
        DayRhythmIssue.NO_WORK_HOURS -> R.string.core_designsystem_issue_no_work_hours
        DayRhythmIssue.WORK_OUTSIDE_AWAKE_HOURS -> R.string.core_designsystem_issue_work_outside_awake
    },
)
