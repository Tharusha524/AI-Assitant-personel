package com.lifepilot.feature.habits

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.notifications.ReminderPermissions

/**
 * Shown under a habit reminder when the phone would not show it. Re-checked when the screen
 * comes back from the settings page. (The task editor has the same banner for task reminders.)
 */
@Composable
internal fun NotificationPermissionBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ReminderPermissions.notificationsAllowed(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        allowed = ReminderPermissions.notificationsAllowed(context)
        onPauseOrDispose {}
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted && ReminderPermissions.notificationsAllowed(context)
        denied = !granted
    }
    if (allowed) return
    val canAsk = ReminderPermissions.notificationsNeedRuntimeRequest && !denied
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().testTag("habit_permission_banner"),
    ) {
        Column(Modifier.padding(start = LpSpacing.l, end = LpSpacing.s, top = LpSpacing.m)) {
            Text(
                stringResource(R.string.feature_habits_notifications_off),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(
                onClick = {
                    if (canAsk) {
                        request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startSafely(ReminderPermissions.notificationSettingsIntent(context))
                    }
                },
                modifier = Modifier.padding(top = LpSpacing.xs),
            ) { Text(stringResource(if (canAsk) R.string.feature_habits_allow else R.string.feature_habits_open_settings)) }
        }
    }
}

private fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No settings page on this phone; the banner stays.
    }
}
