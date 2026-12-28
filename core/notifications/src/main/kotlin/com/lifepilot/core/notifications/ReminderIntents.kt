package com.lifepilot.core.notifications

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.lifepilot.domain.voice.CheckInKind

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

    /** RoboFace on its own, from the floating bubble. */
    const val SCREEN_ROBOFACE_HOME = "roboface"

    /** RoboFace showing one task's reminder: "roboface/<task id>". */
    private const val SCREEN_ROBOFACE = "roboface/"

    fun roboFaceScreen(taskId: Long): String = SCREEN_ROBOFACE + taskId

    /** The task of a [roboFaceScreen] name; null for every other screen. */
    fun roboFaceTaskId(screen: String): Long? =
        if (screen.startsWith(SCREEN_ROBOFACE)) screen.removePrefix(SCREEN_ROBOFACE).toLongOrNull()?.takeIf { it > 0 } else null

    /** RoboFace saying a check-in: "roboface/checkin/<kind>". */
    private const val SCREEN_CHECK_IN = "roboface/checkin/"

    fun checkInScreen(kind: CheckInKind): String = SCREEN_CHECK_IN + kind.name

    /** The kind of a [checkInScreen] name; null for every other screen. */
    fun checkInKind(screen: String): CheckInKind? =
        if (screen.startsWith(SCREEN_CHECK_IN)) CheckInKind.entries.firstOrNull { it.name == screen.removePrefix(SCREEN_CHECK_IN) } else null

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

    /** Opens the app at one of the screens above. */
    fun openScreen(context: Context, screen: String): Intent? =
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
