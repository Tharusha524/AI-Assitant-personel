package com.lifepilot.core.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Sets and cancels one alarm per task with AlarmManager. */
@Singleton
class ReminderAlarms @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val alarmManager: AlarmManager? = context.getSystemService()

    /**
     * Fires at [at] even in Doze. Exact when allowed; otherwise Android may deliver it a few
     * minutes late, which is still better than no reminder.
     */
    fun set(taskId: Long, at: Instant) {
        val manager = alarmManager ?: return
        val pending = pendingIntent(taskId, at)
        val millis = at.toEpochMilli()
        try {
            if (canScheduleExact(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
            }
        } catch (_: SecurityException) {
            // The exact-alarm permission was revoked between the check and the call.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
        }
    }

    fun cancel(taskId: Long) {
        val pending = PendingIntent.getBroadcast(
            context,
            ReminderIntents.intId(taskId),
            fireIntent(taskId, at = null),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager?.cancel(pending)
        pending.cancel()
    }

    private fun pendingIntent(taskId: Long, at: Instant): PendingIntent = PendingIntent.getBroadcast(
        context,
        ReminderIntents.intId(taskId),
        fireIntent(taskId, at),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun fireIntent(taskId: Long, at: Instant?) = Intent(context, ReminderReceiver::class.java).apply {
        action = ReminderIntents.ACTION_FIRE
        data = ReminderIntents.taskUri(taskId)
        putExtra(ReminderIntents.EXTRA_TASK_ID, taskId)
        if (at != null) putExtra(ReminderIntents.EXTRA_TRIGGER_AT, at.toEpochMilli())
    }

    companion object {
        fun canScheduleExact(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.getSystemService<AlarmManager>()?.canScheduleExactAlarms() == true
    }
}
