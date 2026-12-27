package com.lifepilot.core.notifications

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Shared names for the intents this module sends and the app receives. */
object ReminderIntents {
    /** Put on the launch intent when a reminder is tapped: the app opens this task. */
    const val EXTRA_OPEN_TASK_ID = "com.lifepilot.extra.OPEN_TASK_ID"

    /** Put on the launch intent by habit and focus notifications: the app opens this screen. */
    const val EXTRA_OPEN_SCREEN = "com.lifepilot.extra.OPEN_SCREEN"
    const val SCREEN_HABITS = "habits"
    const val SCREEN_FOCUS = "focus"
    const val SCREEN_LIFESTYLE = "lifestyle"
    const val SCREEN_ANALYTICS = "analytics"

    /** Put on the launch intent by the home screen widget's "+" button: the app opens a new task. */
    const val SCREEN_NEW_TASK = "new_task"

    internal const val EXTRA_TASK_ID = "com.lifepilot.extra.TASK_ID"
    internal const val EXTRA_TRIGGER_AT = "com.lifepilot.extra.TRIGGER_AT"
    internal const val EXTRA_SNOOZE = "com.lifepilot.extra.SNOOZE"
    internal const val ACTION_FIRE = "com.lifepilot.action.REMINDER_FIRE"
    internal const val ACTION_SNOOZE = "com.lifepilot.action.REMINDER_SNOOZE"

    /**
     * A unique data URI per task makes each task's PendingIntent distinct, whatever the
     * request code, so one task's alarm never replaces another's.
     */
    internal fun taskUri(taskId: Long, suffix: String = ""): Uri = Uri.parse("lifepilot://reminder/$taskId$suffix")

    /** Notification ids and request codes are ints; task ids are longs. */
    internal fun intId(taskId: Long): Int = (taskId xor (taskId ushr 32)).toInt()

    internal fun openScreen(context: Context, screen: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(EXTRA_OPEN_SCREEN, screen)
            data = Uri.parse("lifepilot://open/$screen")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

    internal fun openTask(context: Context, taskId: Long): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(EXTRA_OPEN_TASK_ID, taskId)
            data = taskUri(taskId, "/open")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
}
