package com.lifepilot.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.analytics.PeriodReport
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.analytics.ReportReader
import com.lifepilot.domain.analytics.WeeklyReport
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The weekly summary: one alarm on the evening of the week's last day. When it fires, the week is
 * read through [ReportReader] (the same numbers as the Insights screen) and shown only if
 * something was recorded. The lock screen shows only "Your weekly summary is ready".
 */
@Singleton
class WeeklyReportSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reports: ReportReader,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private var scheduledAt: Instant? = null
    private var started = false

    fun start() {
        if (started) return
        started = true
        createChannel()
        scope.launch {
            preferences.preferences
                .map { it.weeklyReport to it.firstDayOfWeek }
                .distinctUntilChanged()
                .collect { runCatching { apply(force = false) } }
        }
    }

    /** [force] is for restart, clock and time-zone events, after which the alarm may be gone. */
    suspend fun syncNow(force: Boolean = false) = apply(force)

    suspend fun onAlarm() {
        mutex.withLock {
            scheduledAt = null
            if (preferences.preferences.first().weeklyReport) {
                val report = reports.read(ReportPeriod.WEEK, 0, time.zonedNow())
                if (WeeklyReport.worthSending(report)) show(report)
            }
        }
        apply(force = false)
    }

    private suspend fun apply(force: Boolean) = mutex.withLock {
        val prefs = preferences.preferences.first()
        if (force) scheduledAt = null
        if (!prefs.weeklyReport) {
            Alarms.cancel(context, REQUEST_CODE, fireIntent(null))
            scheduledAt = null
            NotificationManagerCompat.from(context).cancel(TAG, 0)
            return@withLock
        }
        val at = WeeklyReport.nextAt(time.zonedNow(), prefs.firstDayOfWeek).toInstant()
        if (scheduledAt != at) {
            Alarms.set(context, at, Alarms.broadcast(context, REQUEST_CODE, fireIntent(at)))
            scheduledAt = at
        }
    }

    private fun show(report: PeriodReport) {
        if (!ReminderNotifier.notificationsAllowed(context)) return
        val parts = buildList {
            add(context.resources.getQuantityString(R.plurals.core_notifications_report_tasks, report.tasks.completed, report.tasks.completed))
            if (report.focus.minutes > 0) add(context.getString(R.string.core_notifications_report_focus, duration(report.focus.minutes)))
            report.habits.percent?.let { add(context.getString(R.string.core_notifications_report_habits, it)) }
        }
        val summary = parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
        val title = context.getString(R.string.core_notifications_report_title)
        val public = NotificationCompat.Builder(context, CHANNEL_REPORT)
            .setSmallIcon(R.drawable.ic_stat_report)
            .setContentTitle(context.getString(R.string.core_notifications_report_public))
            .build()
        val builder = NotificationCompat.Builder(context, CHANNEL_REPORT)
            .setSmallIcon(R.drawable.ic_stat_report)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary + "\n" + context.getString(R.string.core_notifications_report_more)))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
        ReminderIntents.openScreen(context, ReminderIntents.SCREEN_ANALYTICS)?.let { open ->
            builder.setContentIntent(PendingIntent.getActivity(context, REQUEST_CODE, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        try {
            NotificationManagerCompat.from(context).notify(TAG, 0, builder.build())
        } catch (_: SecurityException) {
            // Notifications were turned off a moment ago.
        }
    }

    private fun duration(minutes: Long): String {
        val h = (minutes / 60).toInt()
        val m = (minutes % 60).toInt()
        return when {
            h == 0 -> context.getString(R.string.core_notifications_minutes, m)
            m == 0 -> context.getString(R.string.core_notifications_hours, h)
            else -> context.getString(R.string.core_notifications_hours_minutes, h, m)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_REPORT,
            context.getString(R.string.core_notifications_channel_report),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.core_notifications_channel_report_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun fireIntent(at: Instant?) = Intent(context, WeeklyReportReceiver::class.java).apply {
        action = ACTION_FIRE
        data = Uri.parse("lifepilot://report/weekly")
        if (at != null) putExtra(ReminderIntents.EXTRA_TRIGGER_AT, at.toEpochMilli())
    }

    companion object {
        const val CHANNEL_REPORT = "weekly_report"
        internal const val ACTION_FIRE = "com.lifepilot.action.WEEKLY_REPORT"
        private const val TAG = "weekly_report"
        private const val REQUEST_CODE = 0x5EE7
    }
}
