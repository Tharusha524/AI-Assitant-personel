package com.lifepilot.domain.voice

import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitStats
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.byDueDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** RoboFace's two short daily messages: what is ahead in the morning, how it went in the evening. */
enum class CheckInKind { MORNING, EVENING }

/**
 * The words of one check-in. [withoutNames] says the same with no task names, for speaking
 * aloud while the app lock is on.
 */
data class CheckInMessage(
    val kind: CheckInKind,
    val text: String,
    val withoutNames: String,
    /** False when there is nothing to tell, so no notification is sent. */
    val worthSending: Boolean = true,
)

/** The rules for check-ins: when they come and what they say. Counted in code, never by the AI. */
object CheckIn {
    private const val MAX_NAME = 80

    /** The next time the clock shows [at], strictly after [now]. */
    fun nextAt(now: ZonedDateTime, at: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(at).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(at).atZone(now.zone)
    }

    fun message(
        kind: CheckInKind,
        tasks: List<Task>,
        habits: List<Habit>,
        today: LocalDate,
        zone: ZoneId,
        firstDayOfWeek: DayOfWeek,
        is24Hour: Boolean,
    ): CheckInMessage {
        val due = tasks.filter { it.isOpen && it.dueDate != null && it.dueDate <= today }.sortedWith(byDueDate)
        val habitsLeft = habits.count { it.isLeftOn(today, zone, firstDayOfWeek) }
        return when (kind) {
            CheckInKind.MORNING -> morning(due, habitsLeft, today, is24Hour)
            CheckInKind.EVENING -> {
                val done = tasks.count { it.status == TaskStatus.COMPLETED && it.completedAt?.atZone(zone)?.toLocalDate() == today }
                evening(done, due, habitsLeft)
            }
        }
    }

    private fun morning(due: List<Task>, habitsLeft: Int, today: LocalDate, is24Hour: Boolean): CheckInMessage {
        val (now, late) = due.partition { it.dueDate == today }
        val first = now.firstOrNull()?.let { task ->
            name(task) + (task.dueTime?.let { " at " + it.format(clock(is24Hour)) } ?: "")
        }
        val rest = listOfNotNull(
            if (late.isEmpty()) null else count(late.size, "task is overdue", "tasks are overdue"),
            if (habitsLeft == 0) null else "You have ${count(habitsLeft, "habit to do", "habits to do")}",
        )
        val count = if (now.isEmpty()) "Nothing is planned for today yet" else "You have ${count(now.size, "task", "tasks")} today"
        return build(CheckInKind.MORNING, count, first, now.size, rest)
    }

    private fun evening(done: Int, left: List<Task>, habitsLeft: Int): CheckInMessage {
        val finished = if (done == 0) null else "You finished ${count(done, "task", "tasks")} today. Well done"
        val habits = if (habitsLeft == 0) null else count(habitsLeft, "habit is not done yet", "habits are not done yet")
        if (left.isEmpty()) {
            val parts = listOfNotNull(finished, habits)
            val text = sentences(parts.ifEmpty { listOf("Nothing is left for today") })
            return CheckInMessage(CheckInKind.EVENING, text, text, worthSending = parts.isNotEmpty())
        }
        val message = build(CheckInKind.EVENING, count(left.size, "task is still open", "tasks are still open"), name(left.first()), left.size, listOfNotNull(habits))
        val start = finished?.let { "$it. " }.orEmpty()
        return message.copy(text = start + message.text, withoutNames = start + message.withoutNames)
    }

    /** "[count]: X." for one task, "[count]. First: X." for more. */
    private fun build(kind: CheckInKind, count: String, first: String?, size: Int, rest: List<String>): CheckInMessage {
        val named = when {
            first == null -> listOf(count)
            size == 1 -> listOf("$count: $first")
            else -> listOf(count, "First: $first")
        }
        return CheckInMessage(kind, sentences(named + rest), sentences(listOf(count) + rest))
    }

    private fun sentences(parts: List<String>) = parts.joinToString(" ") { if (it.last() in "?!") it else "$it." }

    private fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

    private fun name(task: Task): String {
        val title = task.title.replace(Regex("\\s+"), " ").trim().trimEnd('.', ',', ';', ':')
        return if (title.length <= MAX_NAME) title else title.take(MAX_NAME).substringBeforeLast(' ') + "…"
    }

    private fun clock(is24Hour: Boolean) = DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.ENGLISH)

    /** Still wanted on [day]: scheduled, not done, and the week's target not reached. */
    private fun Habit.isLeftOn(day: LocalDate, zone: ZoneId, firstDayOfWeek: DayOfWeek): Boolean {
        if (archived || !schedule.isValid || day in checks) return false
        return HabitStats.of(this, day, createdAt.atZone(zone).toLocalDate(), firstDayOfWeek).scheduledToday
    }
}
