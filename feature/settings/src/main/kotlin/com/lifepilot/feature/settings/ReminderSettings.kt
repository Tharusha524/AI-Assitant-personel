package com.lifepilot.feature.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import com.lifepilot.core.notifications.ReminderPermissions

/**
 * What the phone allows for reminders. Every row says plainly what is wrong and has one button
 * that fixes it. Re-checked when the screen comes back from the system settings.
 */
@Composable
internal fun ReminderSettingsRows() {
    val context = LocalContext.current
    var notificationsOn by remember { mutableStateOf(ReminderPermissions.notificationsAllowed(context)) }
    var exactOn by remember { mutableStateOf(ReminderPermissions.exactAlarmsAllowed(context)) }
    var batteryOk by remember { mutableStateOf(ReminderPermissions.batteryUnrestricted(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = ReminderPermissions.notificationsAllowed(context)
        exactOn = ReminderPermissions.exactAlarmsAllowed(context)
        batteryOk = ReminderPermissions.batteryUnrestricted(context)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = granted && ReminderPermissions.notificationsAllowed(context)
        denied = !granted
    }

    Column {
        StatusRow(
            title = stringResource(R.string.feature_settings_notifications),
            status = stringResource(if (notificationsOn) R.string.feature_settings_notifications_on else R.string.feature_settings_notifications_off),
            action = when {
                notificationsOn -> null
                ReminderPermissions.notificationsNeedRuntimeRequest && !denied -> stringResource(R.string.feature_settings_allow)
                else -> stringResource(R.string.feature_settings_open_settings)
            },
            onAction = {
                if (ReminderPermissions.notificationsNeedRuntimeRequest && !denied) {
                    request.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startSafely(ReminderPermissions.notificationSettingsIntent(context))
                }
            },
            tag = "settings_notifications",
        )
        val exactIntent = ReminderPermissions.exactAlarmSettingsIntent(context)
        if (exactIntent != null) {
            StatusRow(
                title = stringResource(R.string.feature_settings_exact_alarms),
                status = stringResource(if (exactOn) R.string.feature_settings_exact_on else R.string.feature_settings_exact_off),
                action = if (exactOn) null else stringResource(R.string.feature_settings_allow),
                onAction = { context.startSafely(exactIntent) },
                tag = "settings_exact_alarms",
            )
        }
        StatusRow(
            title = stringResource(R.string.feature_settings_battery),
            status = stringResource(if (batteryOk) R.string.feature_settings_battery_ok else R.string.feature_settings_battery_optimized),
            action = if (batteryOk) null else stringResource(R.string.feature_settings_open_settings),
            onAction = { context.startSafely(ReminderPermissions.batterySettingsIntent()) },
            tag = "settings_battery",
        )
    }
}

@Composable
private fun StatusRow(title: String, status: String, action: String?, onAction: () -> Unit, tag: String) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(status) },
        trailingContent = action?.let { { TextButton(onClick = onAction) { Text(it) } } },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.testTag(tag),
    )
}

private fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No such settings page on this phone.
    }
}
