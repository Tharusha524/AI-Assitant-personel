package com.lifepilot.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lifepilot.domain.model.SnoozeOption
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Instant

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface ReminderEntryPoint {
    fun reminderSync(): ReminderSync

    @ApplicationScope
    fun scope(): CoroutineScope
}

/**
 * Runs [block] off the main thread and keeps the receiver alive until it finishes.
 * Database work here takes milliseconds, well inside the ten seconds Android allows.
 */
private fun BroadcastReceiver.runAsync(context: Context, block: suspend (ReminderSync) -> Unit) {
    val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, ReminderEntryPoint::class.java)
    val pending = goAsync()
    entryPoint.scope().launch {
        try {
            block(entryPoint.reminderSync())
        } finally {
            pending.finish()
        }
    }
}

/** An alarm went off. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderIntents.ACTION_FIRE) return
        val taskId = intent.getLongExtra(ReminderIntents.EXTRA_TASK_ID, -1L)
        val at = intent.getLongExtra(ReminderIntents.EXTRA_TRIGGER_AT, -1L)
        if (taskId < 0 || at < 0) return
        runAsync(context) { it.onAlarm(taskId, Instant.ofEpochMilli(at)) }
    }
}

/** A snooze button on a reminder was tapped. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderIntents.ACTION_SNOOZE) return
        val taskId = intent.getLongExtra(ReminderIntents.EXTRA_TASK_ID, -1L)
        val option = SnoozeOption.entries.firstOrNull { it.name == intent.getStringExtra(ReminderIntents.EXTRA_SNOOZE) }
        if (taskId < 0 || option == null) return
        runAsync(context) { it.snooze(taskId, option) }
    }
}

/** Restart, app update, clock or time-zone change, or exact-alarm permission change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        runAsync(context) { it.syncNow(force = true) }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
