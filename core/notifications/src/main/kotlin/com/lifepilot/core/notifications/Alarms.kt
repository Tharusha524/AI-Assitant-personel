package com.lifepilot.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import java.time.Instant

/** The one way this module sets and cancels alarms, so every alarm behaves the same. */
internal object Alarms {

    /**
     * Fires [pending] at [at], even in Doze. Exact when allowed; otherwise Android may deliver
     * it a few minutes late, which is still better than nothing.
     */
    fun set(context: Context, at: Instant, pending: PendingIntent) {
        val manager = context.getSystemService<AlarmManager>() ?: return
        val millis = at.toEpochMilli()
        try {
            if (ReminderAlarms.canScheduleExact(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            }
        } catch (_: SecurityException) {
            // The exact-alarm permission was revoked between the check and the call.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }

    /** A broadcast PendingIntent that replaces any earlier one for the same intent. */
    fun broadcast(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Cancels the alarm set with an intent that matches [intent] (extras are not compared). */
    fun cancel(context: Context, requestCode: Int, intent: Intent) {
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        context.getSystemService<AlarmManager>()?.cancel(pending)
        pending.cancel()
    }
}
