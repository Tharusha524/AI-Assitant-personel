package com.lifepilot.domain.model

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * When this task's reminder should fire, or null if it has none.
 *
 * A reminder needs a due date, a due time and a "minutes before" choice. The time is worked out
 * in the current time zone every time, so after a zone change "9:00" still means 9:00 local.
 * A snooze replaces the normal time. Completed and cancelled tasks never remind.
 */
fun Task.reminderTrigger(zone: ZoneId): Instant? {
    if (!isOpen) return null
    snoozedUntil?.let { return it }
    val date = dueDate ?: return null
    val time = dueTime ?: return null
    val minutes = reminderMinutesBefore ?: return null
    return date.atTime(time).atZone(zone).toInstant().minus(Duration.ofMinutes(minutes.toLong()))
}

data class ScheduledReminder(val taskId: Long, val at: Instant)

/**
 * @property upcoming reminders to set alarms for, soonest first.
 * @property missed reminders whose time passed while no alarm could fire (phone off, app
 *   updated, clock changed) and that were not shown yet. They are shown at once.
 */
data class ReminderPlan(val upcoming: List<ScheduledReminder>, val missed: List<ScheduledReminder>)

object ReminderPlanner {
    /** Android allows an app about 500 alarms; the soonest 100 is plenty and is refreshed often. */
    const val MAX_SCHEDULED = 100

    /** A reminder missed by more than this is old news and is skipped. */
    val MISSED_WINDOW: Duration = Duration.ofHours(12)

    fun plan(tasks: List<Task>, now: Instant, zone: ZoneId): ReminderPlan {
        val upcoming = mutableListOf<ScheduledReminder>()
        val missed = mutableListOf<ScheduledReminder>()
        val oldest = now.minus(MISSED_WINDOW)
        for (task in tasks) {
            val at = task.reminderTrigger(zone) ?: continue
            when {
                at.isAfter(now) -> upcoming += ScheduledReminder(task.id, at)
                at.isAfter(oldest) && task.lastReminderAt != at -> missed += ScheduledReminder(task.id, at)
            }
        }
        return ReminderPlan(
            upcoming = upcoming.sortedWith(compareBy({ it.at }, { it.taskId })).take(MAX_SCHEDULED),
            missed = missed.sortedWith(compareBy({ it.at }, { it.taskId })),
        )
    }
}

/** The snooze buttons on a reminder notification. */
enum class SnoozeOption {
    TEN_MINUTES,
    ONE_HOUR,

    /** The next time the user wakes up, at least a few hours away. */
    TOMORROW;

    fun until(now: Instant, zone: ZoneId, rhythm: DayRhythm): Instant = when (this) {
        TEN_MINUTES -> now.plus(Duration.ofMinutes(10))
        ONE_HOUR -> now.plus(Duration.ofHours(1))
        TOMORROW -> {
            val local = now.atZone(zone)
            var candidate = local.toLocalDate().atTime(rhythm.wakeTime).atZone(zone)
            // At 01:00 with a 07:00 wake time, "tomorrow" means this morning; at 06:30 it would be
            // only 30 minutes away, so it means the morning after.
            while (Duration.between(local, candidate) < MIN_TOMORROW_GAP) candidate = candidate.plusDays(1)
            candidate.toInstant()
        }
    }

    companion object {
        private val MIN_TOMORROW_GAP: Duration = Duration.ofHours(4)
    }
}
