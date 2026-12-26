package com.lifepilot.core.notifications

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.getSystemService

/** What the phone allows for reminders, and where the user can change it. */
object ReminderPermissions {
    /** Android 13+ asks for notifications at run time; older versions allow them by default. */
    val notificationsNeedRuntimeRequest: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun notificationsAllowed(context: Context): Boolean = ReminderNotifier.notificationsAllowed(context)

    fun exactAlarmsAllowed(context: Context): Boolean = ReminderAlarms.canScheduleExact(context)

    /** Battery optimization can stop background work on some phones (notably Samsung). */
    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) == true

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    /** Null before Android 12, where exact alarms need no permission. */
    fun exactAlarmSettingsIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        } else {
            null
        }

    /** The system list of battery-optimized apps. Needs no extra permission. */
    fun batterySettingsIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
