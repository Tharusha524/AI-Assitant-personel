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
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.model.nextReminder
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.domain.voice.SpokenReminder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps one alarm per habit that has a reminder, set for the next day the habit is still wanted
 * (see [nextReminder]). Works like [ReminderSync] does for tasks.
 */
@Singleton
class HabitReminderSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val habits: HabitRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val manager = NotificationManagerCompat.from(context)

    /** Alarms set by this process: habit id to time. */
    private val scheduled = mutableMapOf<Long, Instant>()

    /** Reminders shown by this process, in case the list arrives before the mark is saved. */
    private val shown = mutableMapOf<Long, Instant>()
    private var started = false

    fun start() {
        if (started) return
        started = true
        createChannel()
        scope.launch {
            combine(habits.observeHabits(), firstDayOfWeek()) { list, firstDay -> list to firstDay }
                .collect { (list, firstDay) -> apply(list, firstDay, force = false) }
        }
    }

    /** [force] is for restart, clock and time-zone events, after which alarms may be gone. */
    suspend fun syncNow(force: Boolean = false) =
        apply(habits.observeHabits().first(), firstDayOfWeek().first(), force)

    /** Called by the alarm. Shows the reminder if the habit is still wanted at [at]; returns what to say aloud. */
    suspend fun onAlarm(habitId: Long, at: Instant): SpokenReminder? {
        var fired: SpokenReminder? = null
        val habit = habits.observeHabit(habitId).first()
        val firstDay = firstDayOfWeek().first()
        mutex.withLock {
            scheduled.remove(habitId)
            if (habit != null && habit.isDueAt(at, time.zone(), firstDay) && habit.lastReminderAt != at && shown[habitId] != at) {
                show(habit, at, firstDay)
                if (ReminderNotifier.notificationsAllowed(context)) fired = SpokenReminder.Habit(habit.title)
            }
        }
        syncNow()
        return fired
    }

    /** The "Done" button on the reminder. */
    suspend fun markDoneToday(habitId: Long) {
        habits.setDone(habitId, time.today(), true)
        manager.cancel(TAG, ReminderIntents.intId(habitId))
        syncNow()
    }

    private suspend fun apply(all: List<Habit>, firstDay: DayOfWeek, force: Boolean) = mutex.withLock {
        val now = time.zonedNow()
        if (force) scheduled.clear()

        val wanted = all.mapNotNull { habit -> habit.nextReminder(now, firstDay)?.let { habit.id to it } }.toMap()
        for ((habitId, at) in wanted) {
            if (scheduled[habitId] != at) {
                Alarms.set(context, at, Alarms.broadcast(context, ReminderIntents.intId(habitId), fireIntent(habitId, at)))
                scheduled[habitId] = at
            }
        }
        (scheduled.keys - wanted.keys).forEach { habitId ->
            Alarms.cancel(context, ReminderIntents.intId(habitId), fireIntent(habitId, at = null))
            scheduled.remove(habitId)
        }

        // After a restart or clock change an alarm may have been lost: show a reminder from the
        // last couple of hours that was never shown.
        if (force) {
            val since = now.minus(MISSED_WINDOW)
            all.forEach { habit ->
                val recent = habit.nextReminder(since, firstDay)
                if (recent != null && !recent.isAfter(now.toInstant()) &&
                    habit.lastReminderAt != recent && shown[habit.id] != recent
                ) {
                    show(habit, recent, firstDay)
                }
            }
        }

        // Take down reminders for habits that were done, archived or deleted since.
        val today = now.toLocalDate()
        val keep = all.filter { !it.archived && today !in it.checks }.map { ReminderIntents.intId(it.id) }.toSet()
        shownIds().filter { it !in keep }.forEach { manager.cancel(TAG, it) }
    }

    /** Call with [mutex] held. */
    private suspend fun show(habit: Habit, at: Instant, firstDay: DayOfWeek) {
        if (ReminderNotifier.notificationsAllowed(context)) {
            val today = time.today()
            val created = habit.createdAt.atZone(time.zone()).toLocalDate()
            val streak = HabitStats.of(habit, today, created, firstDay).currentStreak
            val id = ReminderIntents.intId(habit.id)
            val builder = NotificationCompat.Builder(context, CHANNEL_HABITS)
                .setSmallIcon(R.drawable.ic_stat_habit)
                .setContentTitle(habit.title)
                .setContentText(
                    if (streak > 0) {
                        context.resources.getQuantityString(R.plurals.core_notifications_habit_streak, streak, streak)
                    } else {
                        context.getString(R.string.core_notifications_habit_time)
                    },
                )
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .addAction(0, context.getString(R.string.core_notifications_habit_done), doneIntent(habit.id))
            ReminderIntents.openScreen(context, ReminderIntents.SCREEN_HABITS)?.let { open ->
                builder.setContentIntent(
                    PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
                )
            }
            try {
                manager.notify(TAG, id, builder.build())
            } catch (_: SecurityException) {
                // Notifications were turned off a moment ago.
            }
        }
        shown[habit.id] = at
        habits.markReminderShown(habit.id, at)
    }

    private fun shownIds(): List<Int> =
        context.getSystemService(NotificationManager::class.java)
            ?.activeNotifications
            ?.filter { it.tag == TAG }
            ?.map { it.id }
            .orEmpty()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_HABITS,
            context.getString(R.string.core_notifications_channel_habits),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.core_notifications_channel_habits_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun firstDayOfWeek() = preferences.preferences.map { it.firstDayOfWeek }.distinctUntilChanged()

    private fun fireIntent(habitId: Long, at: Instant?) = Intent(context, HabitReminderReceiver::class.java).apply {
        action = ACTION_FIRE
        data = habitUri(habitId)
        putExtra(EXTRA_HABIT_ID, habitId)
        if (at != null) putExtra(ReminderIntents.EXTRA_TRIGGER_AT, at.toEpochMilli())
    }

    private fun doneIntent(habitId: Long): PendingIntent = Alarms.broadcast(
        context,
        ReminderIntents.intId(habitId),
        Intent(context, HabitReminderReceiver::class.java).apply {
            action = ACTION_DONE
            data = habitUri(habitId, "/done")
            putExtra(EXTRA_HABIT_ID, habitId)
        },
    )

    companion object {
        const val CHANNEL_HABITS = "habit_reminders"
        private const val TAG = "habit"
        internal const val ACTION_FIRE = "com.lifepilot.action.HABIT_FIRE"
        internal const val ACTION_DONE = "com.lifepilot.action.HABIT_DONE"
        internal const val EXTRA_HABIT_ID = "com.lifepilot.extra.HABIT_ID"
        private val MISSED_WINDOW: Duration = Duration.ofHours(2)

        private fun habitUri(habitId: Long, suffix: String = ""): Uri = Uri.parse("lifepilot://habit/$habitId$suffix")
    }
}

/** The reminder at [at] is still wanted: it is the first one due from just before [at]. */
internal fun Habit.isDueAt(at: Instant, zone: ZoneId, firstDay: DayOfWeek): Boolean =
    nextReminder(at.minusSeconds(1).atZone(zone), firstDay) == at
