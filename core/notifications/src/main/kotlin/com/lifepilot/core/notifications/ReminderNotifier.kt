package com.lifepilot.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lifepilot.domain.model.SnoozeOption
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TimeFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Builds, shows and removes reminder notifications. One notification per task. */
@Singleton
class ReminderNotifier @Inject constructor(@param:ApplicationContext private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.core_notifications_channel_reminders),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.core_notifications_channel_reminders_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    /** Returns false when the user has not allowed notifications. */
    fun show(task: Task, today: LocalDate, timeFormat: TimeFormat, openRoboFace: Boolean = false): Boolean {
        if (!notificationsAllowed(context)) return false
        val id = ReminderIntents.intId(task.id)
        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(task.title)
            .setContentText(dueText(task, today, timeFormat))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        if (task.description.isNotBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(task.description))
        }
        val tap = if (openRoboFace) ReminderIntents.openScreen(context, ReminderIntents.roboFaceScreen(task.id)) else ReminderIntents.openTask(context, task.id)
        tap?.let { open ->
            builder.setContentIntent(
                PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        }
        SNOOZE_BUTTONS.forEach { (option, label) ->
            builder.addAction(0, context.getString(label), snoozeIntent(task.id, option))
        }
        return try {
            manager.notify(id, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancel(taskId: Long) = manager.cancel(ReminderIntents.intId(taskId))

    internal fun cancelByNotificationId(id: Int) = manager.cancel(id)

    /** Notification ids of reminders currently on screen. */
    fun shownNotificationIds(): Set<Int> =
        context.getSystemService(NotificationManager::class.java)
            ?.activeNotifications
            ?.filter { it.notification.channelIdCompat() == CHANNEL_REMINDERS }
            ?.map { it.id }
            ?.toSet()
            .orEmpty()

    private fun android.app.Notification.channelIdCompat(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) channelId else CHANNEL_REMINDERS

    private fun snoozeIntent(taskId: Long, option: SnoozeOption): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderIntents.ACTION_SNOOZE
            data = ReminderIntents.taskUri(taskId, "/snooze/${option.name}")
            putExtra(ReminderIntents.EXTRA_TASK_ID, taskId)
            putExtra(ReminderIntents.EXTRA_SNOOZE, option.name)
        }
        return PendingIntent.getBroadcast(
            context,
            ReminderIntents.intId(taskId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun dueText(task: Task, today: LocalDate, timeFormat: TimeFormat): String {
        val date = task.dueDate ?: return ""
        val time = task.dueTime ?: return ""
        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val is24 = when (timeFormat) {
            TimeFormat.SYSTEM -> DateFormat.is24HourFormat(context)
            TimeFormat.TWELVE_HOUR -> false
            TimeFormat.TWENTY_FOUR_HOUR -> true
        }
        val timeText = time.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", locale))
        return if (date == today) {
            context.getString(R.string.core_notifications_due_at, timeText)
        } else {
            val dateText = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
            context.getString(R.string.core_notifications_due_on_at, dateText, timeText)
        }
    }

    companion object {
        const val CHANNEL_REMINDERS = "task_reminders"

        private val SNOOZE_BUTTONS = listOf(
            SnoozeOption.TEN_MINUTES to R.string.core_notifications_snooze_10,
            SnoozeOption.ONE_HOUR to R.string.core_notifications_snooze_hour,
            SnoozeOption.TOMORROW to R.string.core_notifications_snooze_tomorrow,
        )

        fun notificationsAllowed(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
}
