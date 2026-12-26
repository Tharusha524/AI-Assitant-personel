package com.lifepilot.feature.tasks.editor

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lifepilot.core.designsystem.component.dueDateLabel
import com.lifepilot.core.designsystem.component.durationLabel
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.notifications.ReminderPermissions
import com.lifepilot.feature.tasks.R
import java.time.LocalDate

/** Minutes before the due time. null = no reminder. */
internal val REMINDER_CHOICES: List<Int?> = listOf(null, 0, 5, 10, 15, 30, 60, 24 * 60)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderSection(
    draft: EditorDraft,
    today: LocalDate,
    is24Hour: Boolean,
    onEdit: ((EditorDraft) -> EditorDraft) -> Unit,
) {
    val date = draft.dueDate
    val time = draft.dueTime
    if (date == null || time == null) {
        Text(
            stringResource(R.string.feature_tasks_reminder_needs_time),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val choices = (REMINDER_CHOICES + draft.reminderMinutes).distinct()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        choices.forEach { minutes ->
            FilterChip(
                selected = draft.reminderMinutes == minutes,
                onClick = { onEdit { it.copy(reminderMinutes = minutes) } },
                label = { Text(reminderChoiceLabel(minutes)) },
                modifier = Modifier.testTag("reminder_${minutes ?: "none"}"),
            )
        }
    }
    val minutes = draft.reminderMinutes ?: return

    val at = date.atTime(time).minusMinutes(minutes.toLong())
    val clock = formatTime(at.toLocalTime(), is24Hour, currentLocale())
    Text(
        if (at.toLocalDate() == date) {
            stringResource(R.string.feature_tasks_reminder_at, clock)
        } else {
            stringResource(R.string.feature_tasks_reminder_on_at, dueDateLabel(at.toLocalDate(), today), clock)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ReminderPermissionBanner()
}

@Composable
private fun reminderChoiceLabel(minutes: Int?): String = when (minutes) {
    null -> stringResource(R.string.feature_tasks_none)
    0 -> stringResource(R.string.feature_tasks_reminder_at_time)
    24 * 60 -> stringResource(R.string.feature_tasks_reminder_day_before)
    else -> durationLabel(minutes)
}

/**
 * Explains, in place, when the phone would stop this reminder from working, with a button that
 * fixes it. Re-checked whenever the screen comes back, for example after the settings page.
 */
@Composable
internal fun ReminderPermissionBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var notificationsOn by remember { mutableStateOf(ReminderPermissions.notificationsAllowed(context)) }
    var exactOn by remember { mutableStateOf(ReminderPermissions.exactAlarmsAllowed(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = ReminderPermissions.notificationsAllowed(context)
        exactOn = ReminderPermissions.exactAlarmsAllowed(context)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = granted && ReminderPermissions.notificationsAllowed(context)
        denied = !granted
    }

    when {
        !notificationsOn -> Banner(
            text = stringResource(R.string.feature_tasks_reminder_notifications_off),
            action = stringResource(
                if (denied || !ReminderPermissions.notificationsNeedRuntimeRequest) R.string.feature_tasks_open_settings
                else R.string.feature_tasks_allow,
            ),
            onAction = {
                if (ReminderPermissions.notificationsNeedRuntimeRequest && !denied) {
                    request.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startSafely(ReminderPermissions.notificationSettingsIntent(context))
                }
            },
            modifier = modifier,
        )
        !exactOn -> Banner(
            text = stringResource(R.string.feature_tasks_reminder_may_be_late),
            action = stringResource(R.string.feature_tasks_allow),
            onAction = { ReminderPermissions.exactAlarmSettingsIntent(context)?.let(context::startSafely) },
            modifier = modifier,
        )
    }
}

@Composable
private fun Banner(text: String, action: String, onAction: () -> Unit, modifier: Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().testTag("reminder_permission_banner"),
    ) {
        Column(Modifier.padding(start = LpSpacing.l, end = LpSpacing.s, top = LpSpacing.m)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            TextButton(onClick = onAction, modifier = Modifier.padding(top = LpSpacing.xs)) { Text(action) }
        }
    }
}

private fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Some phones lack a settings page; the banner simply stays.
    }
}
