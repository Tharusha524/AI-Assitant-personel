package com.lifepilot.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.voice.CheckIn
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.CheckInMessage
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import com.lifepilot.domain.voice.SpokenReminder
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
 * RoboFace's morning and evening check-ins: one daily alarm for each that is turned on. Nothing
 * runs in between; the day's tasks and habits are read when the alarm fires.
 */
@Singleton
class CheckInSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reader: CheckInReader,
    private val settings: RoboFaceSettingsRepository,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    /** Alarms set by this process. */
    private val scheduled = mutableMapOf<CheckInKind, Instant>()
    private var started = false

    fun start() {
        if (started) return
        started = true
        createChannel()
        scope.launch {
            settings.settings
                .map { s -> CheckInKind.entries.map(s::checkInTime) }
                .distinctUntilChanged()
                .collect { runCatching { apply(force = false) } }
        }
    }

    /** [force] is for restart, clock and time-zone events, after which the alarms may be gone. */
    suspend fun syncNow(force: Boolean = false) = apply(force)

    /** Called by the alarm. Returns what to say aloud; null if nothing was shown. */
    suspend fun onAlarm(kind: CheckInKind): SpokenReminder? {
        val message = mutex.withLock {
            scheduled.remove(kind)
            if (settings.settings.first().checkInTime(kind) == null) null else reader.read(kind).takeIf { it.worthSending && show(it) }
        }
        apply(force = false)
        return message?.let(SpokenReminder::CheckIn)
    }

    private suspend fun apply(force: Boolean) = mutex.withLock {
        val current = settings.settings.first()
        if (force) scheduled.clear()
        for (kind in CheckInKind.entries) {
            val clock = current.checkInTime(kind)
            if (clock == null) {
                Alarms.cancel(context, REQUEST_CODE + kind.ordinal, fireIntent(kind))
                scheduled.remove(kind)
                continue
            }
            val at = CheckIn.nextAt(time.zonedNow(), clock).toInstant()
            if (scheduled[kind] != at) {
                Alarms.set(context, at, Alarms.broadcast(context, REQUEST_CODE + kind.ordinal, fireIntent(kind)))
                scheduled[kind] = at
            }
        }
    }

    /** One notification for both kinds, so the evening one replaces a morning one never opened. */
    private fun show(message: CheckInMessage): Boolean {
        if (!ReminderNotifier.notificationsAllowed(context)) return false
        val title = context.getString(
            when (message.kind) {
                CheckInKind.MORNING -> R.string.core_notifications_check_in_morning
                CheckInKind.EVENING -> R.string.core_notifications_check_in_evening
            },
        )
        val public = NotificationCompat.Builder(context, CHANNEL_CHECK_IN)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .build()
        val builder = NotificationCompat.Builder(context, CHANNEL_CHECK_IN)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(message.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
        ReminderIntents.openScreen(context, ReminderIntents.checkInScreen(message.kind))?.let { open ->
            builder.setContentIntent(
                PendingIntent.getActivity(context, REQUEST_CODE + message.kind.ordinal, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        }
        return try {
            NotificationManagerCompat.from(context).notify(TAG, 0, builder.build())
            true
        } catch (_: SecurityException) {
            false // Notifications were turned off a moment ago.
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_CHECK_IN,
            context.getString(R.string.core_notifications_channel_check_in),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.core_notifications_channel_check_in_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun fireIntent(kind: CheckInKind) = Intent(context, CheckInReceiver::class.java).apply {
        action = ACTION_FIRE
        data = Uri.parse("lifepilot://checkin/${kind.name}")
        putExtra(EXTRA_KIND, kind.name)
    }

    companion object {
        const val CHANNEL_CHECK_IN = "check_ins"
        internal const val ACTION_FIRE = "com.lifepilot.action.CHECK_IN"
        internal const val EXTRA_KIND = "com.lifepilot.extra.CHECK_IN_KIND"
        private const val TAG = "check_in"
        private const val REQUEST_CODE = 0xC4EC
    }
}
