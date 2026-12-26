package com.lifepilot.core.notifications

import android.app.AlarmManager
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

    /** Fires at [at], even in Doze (see [Alarms.set]). */
    fun set(taskId: Long, at: Instant) =
        Alarms.set(context, at, Alarms.broadcast(context, ReminderIntents.intId(taskId), fireIntent(taskId, at)))

    fun cancel(taskId: Long) = Alarms.cancel(context, ReminderIntents.intId(taskId), fireIntent(taskId, at = null))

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
