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
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.repository.FocusRepository
import com.lifepilot.domain.repository.FocusTimer
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The focus timer, with no service running: the session is saved in the database, an alarm
 * fires at its planned end, and an ongoing notification shows a countdown the system draws.
 * If the app is closed or the phone sleeps, the alarm still ends the session on time.
 */
@Singleton
class FocusTimerController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sessions: FocusRepository,
    private val tasks: TaskRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) : FocusTimer {

    private val mutex = Mutex()
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, context.getString(R.string.core_notifications_channel_focus), NotificationManager.IMPORTANCE_LOW)
                .apply {
                    description = context.getString(R.string.core_notifications_channel_focus_desc)
                    setShowBadge(false)
                },
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, context.getString(R.string.core_notifications_channel_focus_done), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = context.getString(R.string.core_notifications_channel_focus_done_desc) },
        )
    }

    override suspend fun start(kind: FocusKind, minutes: Int, taskId: Long?) = mutex.withLock {
        val session = sessions.start(kind, minutes, taskId)
        manager.cancel(TAG, ID_DONE)
        showRunning(session)
        Alarms.set(context, session.plannedEnd, Alarms.broadcast(context, REQUEST_END, endIntent(session.id)))
    }

    override suspend fun stop() = mutex.withLock {
        sessions.finishRunning(completed = false)
        Alarms.cancel(context, REQUEST_END, endIntent(sessionId = null))
        manager.cancel(TAG, ID_RUNNING)
    }

    /** The end alarm fired. */
    suspend fun onEnd(sessionId: Long) = mutex.withLock {
        val running = sessions.observeRunning().first()
        when {
            running == null -> manager.cancel(TAG, ID_RUNNING)
            running.id != sessionId -> Unit // an old alarm; the current session has its own
            // Delivered early (inexact alarm): set it again for the real end.
            time.now().isBefore(running.plannedEnd.minus(EARLY_TOLERANCE)) ->
                Alarms.set(context, running.plannedEnd, Alarms.broadcast(context, REQUEST_END, endIntent(running.id)))
            else -> finish(running, announce = true)
        }
    }

    /**
     * Brings the notification and alarm back in step with the database: on app start, after a
     * restart or a clock change. A session that ended while nothing was running is closed; it is
     * announced only if it ended in the last few minutes.
     */
    override suspend fun refresh() = restore()

    suspend fun restore() = mutex.withLock {
        val running = sessions.observeRunning().first()
        val now = time.now()
        when {
            running == null -> manager.cancel(TAG, ID_RUNNING)
            running.isFinished(now) -> finish(running, announce = Duration.between(running.plannedEnd, now) < LATE_ANNOUNCE)
            else -> {
                showRunning(running)
                Alarms.set(context, running.plannedEnd, Alarms.broadcast(context, REQUEST_END, endIntent(running.id)))
            }
        }
    }

    /** "Start break" or "Start focus" on the finished notification. */
    suspend fun startNext(kind: FocusKind, taskId: Long?) {
        val prefs = preferences.preferences.first()
        start(kind, if (kind == FocusKind.FOCUS) prefs.focusMinutes else prefs.breakMinutes, taskId)
    }

    /** Call with [mutex] held. */
    private suspend fun finish(session: FocusSession, announce: Boolean) {
        sessions.finishRunning(completed = true)
        manager.cancel(TAG, ID_RUNNING)
        if (announce) showDone(session)
    }

    private suspend fun showRunning(session: FocusSession) {
        if (!ReminderNotifier.notificationsAllowed(context)) return
        val taskTitle = session.taskId?.let { tasks.observeTask(it).first()?.title }
        val title = when (session.kind) {
            FocusKind.FOCUS -> taskTitle?.let { context.getString(R.string.core_notifications_focus_on, it) }
                ?: context.getString(R.string.core_notifications_focus_running)
            FocusKind.BREAK -> context.getString(R.string.core_notifications_break_running)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.core_notifications_focus_left))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            // The system counts down to the planned end; the app does not need to run.
            .setWhen(session.plannedEnd.toEpochMilli())
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .addAction(0, context.getString(R.string.core_notifications_focus_stop), actionIntent(ACTION_STOP, null, null))
        openFocus()?.let(builder::setContentIntent)
        notify(ID_RUNNING, builder)
    }

    private suspend fun showDone(session: FocusSession) {
        if (!ReminderNotifier.notificationsAllowed(context)) return
        val prefs = preferences.preferences.first()
        val (title, nextKind, nextLabel) = when (session.kind) {
            FocusKind.FOCUS -> Triple(
                context.resources.getQuantityString(R.plurals.core_notifications_focus_done, session.plannedMinutes, session.plannedMinutes),
                FocusKind.BREAK,
                context.resources.getQuantityString(R.plurals.core_notifications_start_break, prefs.breakMinutes, prefs.breakMinutes),
            )
            FocusKind.BREAK -> Triple(
                context.getString(R.string.core_notifications_break_done),
                FocusKind.FOCUS,
                context.resources.getQuantityString(R.plurals.core_notifications_start_focus, prefs.focusMinutes, prefs.focusMinutes),
            )
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, nextLabel, actionIntent(ACTION_START_NEXT, nextKind, session.taskId))
        openFocus()?.let(builder::setContentIntent)
        notify(ID_DONE, builder)
    }

    private fun notify(id: Int, builder: NotificationCompat.Builder) {
        try {
            manager.notify(TAG, id, builder.build())
        } catch (_: SecurityException) {
            // Notifications were turned off a moment ago.
        }
    }

    private fun openFocus(): PendingIntent? = ReminderIntents.openScreen(context, ReminderIntents.SCREEN_FOCUS)?.let {
        PendingIntent.getActivity(context, REQUEST_OPEN, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun endIntent(sessionId: Long?) = Intent(context, FocusTimerReceiver::class.java).apply {
        action = ACTION_END
        data = Uri.parse("lifepilot://focus/end")
        if (sessionId != null) putExtra(EXTRA_SESSION_ID, sessionId)
    }

    private fun actionIntent(action: String, kind: FocusKind?, taskId: Long?): PendingIntent = Alarms.broadcast(
        context,
        REQUEST_ACTION,
        Intent(context, FocusTimerReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("lifepilot://focus/$action")
            kind?.let { putExtra(EXTRA_KIND, it.name) }
            taskId?.let { putExtra(EXTRA_TASK_ID, it) }
        },
    )

    companion object {
        const val CHANNEL_RUNNING = "focus_timer"
        const val CHANNEL_DONE = "focus_done"
        private const val TAG = "focus"
        private const val ID_RUNNING = 1
        private const val ID_DONE = 2
        private const val REQUEST_END = 1
        private const val REQUEST_ACTION = 2
        private const val REQUEST_OPEN = 3
        internal const val ACTION_END = "com.lifepilot.action.FOCUS_END"
        internal const val ACTION_STOP = "com.lifepilot.action.FOCUS_STOP"
        internal const val ACTION_START_NEXT = "com.lifepilot.action.FOCUS_START_NEXT"
        internal const val EXTRA_SESSION_ID = "com.lifepilot.extra.SESSION_ID"
        internal const val EXTRA_KIND = "com.lifepilot.extra.FOCUS_KIND"
        internal const val EXTRA_TASK_ID = "com.lifepilot.extra.FOCUS_TASK_ID"
        private val EARLY_TOLERANCE: Duration = Duration.ofSeconds(5)
        private val LATE_ANNOUNCE: Duration = Duration.ofMinutes(10)
    }
}
