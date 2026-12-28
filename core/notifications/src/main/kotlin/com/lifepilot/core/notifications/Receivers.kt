package com.lifepilot.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.SnoozeOption
import com.lifepilot.domain.voice.CheckInKind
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
    fun habitReminderSync(): HabitReminderSync
    fun lifestyleReminderSync(): LifestyleReminderSync
    fun weeklyReportSync(): WeeklyReportSync
    fun checkInSync(): CheckInSync
    fun focusTimer(): FocusTimerController
    fun reminderVoice(): ReminderVoice

    @ApplicationScope
    fun scope(): CoroutineScope
}

/**
 * Runs [block] off the main thread and keeps the receiver alive until it finishes.
 * Database work here takes milliseconds, well inside the ten seconds Android allows.
 */
private fun BroadcastReceiver.runAsync(context: Context, block: suspend (ReminderEntryPoint) -> Unit) {
    val entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, ReminderEntryPoint::class.java)
    val pending = goAsync()
    entryPoint.scope().launch {
        try {
            block(entryPoint)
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
        runAsync(context) { entry ->
            entry.reminderSync().onAlarm(taskId, Instant.ofEpochMilli(at))?.let { entry.reminderVoice().sayFromReceiver(it) }
        }
    }
}

/** A snooze button on a reminder was tapped. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderIntents.ACTION_SNOOZE) return
        val taskId = intent.getLongExtra(ReminderIntents.EXTRA_TASK_ID, -1L)
        val option = SnoozeOption.entries.firstOrNull { it.name == intent.getStringExtra(ReminderIntents.EXTRA_SNOOZE) }
        if (taskId < 0 || option == null) return
        runAsync(context) { it.reminderSync().snooze(taskId, option) }
    }
}

/** Restart, app update, clock or time-zone change, or exact-alarm permission change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        runAsync(context) {
            // Each part on its own, so one failure does not stop the others.
            runCatching { it.reminderSync().syncNow(force = true) }
            runCatching { it.habitReminderSync().syncNow(force = true) }
            runCatching { it.lifestyleReminderSync().syncNow(force = true) }
            runCatching { it.weeklyReportSync().syncNow(force = true) }
            runCatching { it.checkInSync().syncNow(force = true) }
            runCatching { it.focusTimer().restore() }
        }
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

/** A habit reminder alarm, or the "Done" button on a habit reminder. */
class HabitReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra(HabitReminderSync.EXTRA_HABIT_ID, -1L)
        if (habitId < 0) return
        when (intent.action) {
            HabitReminderSync.ACTION_FIRE -> {
                val at = intent.getLongExtra(ReminderIntents.EXTRA_TRIGGER_AT, -1L)
                if (at >= 0) runAsync(context) { entry ->
                    entry.habitReminderSync().onAlarm(habitId, Instant.ofEpochMilli(at))?.let { entry.reminderVoice().sayFromReceiver(it) }
                }
            }
            HabitReminderSync.ACTION_DONE -> runAsync(context) { it.habitReminderSync().markDoneToday(habitId) }
        }
    }
}

/** A lifestyle reminder alarm, or the "Taken" / "+1 glass" buttons on one. */
class LifestyleReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            LifestyleReminderSync.ACTION_FIRE -> {
                val kind = intent.getStringExtra(LifestyleReminderSync.EXTRA_KIND) ?: return
                val id = intent.getLongExtra(LifestyleReminderSync.EXTRA_ID, 0L)
                val at = intent.getLongExtra(ReminderIntents.EXTRA_TRIGGER_AT, -1L)
                if (at >= 0) runAsync(context) { entry ->
                    entry.lifestyleReminderSync().onAlarm(kind, id, Instant.ofEpochMilli(at))?.let { entry.reminderVoice().sayFromReceiver(it) }
                }
            }
            LifestyleReminderSync.ACTION_TAKEN -> {
                val id = intent.getLongExtra(LifestyleReminderSync.EXTRA_ID, -1L)
                val day = intent.getLongExtra(LifestyleReminderSync.EXTRA_DAY, Long.MIN_VALUE)
                val minute = intent.getIntExtra(LifestyleReminderSync.EXTRA_MINUTE, -1)
                if (id < 0 || day == Long.MIN_VALUE || minute !in 0 until 24 * 60) return
                runAsync(context) {
                    it.lifestyleReminderSync().markTaken(id, java.time.LocalDate.ofEpochDay(day), LifestyleReminderSync.minuteToTime(minute))
                }
            }
            LifestyleReminderSync.ACTION_DRINK -> runAsync(context) { it.lifestyleReminderSync().drinkGlass() }
        }
    }
}

/** The weekly report alarm. */
class WeeklyReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WeeklyReportSync.ACTION_FIRE) return
        runAsync(context) { it.weeklyReportSync().onAlarm() }
    }
}

/** A morning or evening check-in alarm. */
class CheckInReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CheckInSync.ACTION_FIRE) return
        val kind = CheckInKind.entries.firstOrNull { it.name == intent.getStringExtra(CheckInSync.EXTRA_KIND) } ?: return
        runAsync(context) { entry -> entry.checkInSync().onAlarm(kind)?.let { entry.reminderVoice().sayFromReceiver(it) } }
    }
}

/** The focus timer's end alarm, and the buttons on its notifications. */
class FocusTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            FocusTimerController.ACTION_END -> {
                val sessionId = intent.getLongExtra(FocusTimerController.EXTRA_SESSION_ID, -1L)
                if (sessionId >= 0) runAsync(context) { it.focusTimer().onEnd(sessionId) }
            }
            FocusTimerController.ACTION_STOP -> runAsync(context) { it.focusTimer().stop() }
            FocusTimerController.ACTION_START_NEXT -> {
                val kind = FocusKind.entries.firstOrNull { it.name == intent.getStringExtra(FocusTimerController.EXTRA_KIND) } ?: return
                val taskId = intent.getLongExtra(FocusTimerController.EXTRA_TASK_ID, -1L).takeIf { it > 0 }
                runAsync(context) { it.focusTimer().startNext(kind, taskId) }
            }
        }
    }
}
