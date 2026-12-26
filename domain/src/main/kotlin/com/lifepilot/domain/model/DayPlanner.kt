package com.lifepilot.domain.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Something on the planned day, in time order. */
sealed interface PlanBlock {
    val start: LocalDateTime
    val end: LocalDateTime

    /** A task the planner suggests doing at this time. */
    data class Suggested(val task: Task, override val start: LocalDateTime, override val end: LocalDateTime) : PlanBlock

    /** A task that already has this time; the planner works around it. */
    data class Fixed(val task: Task, override val start: LocalDateTime, override val end: LocalDateTime) : PlanBlock

    data class Break(override val start: LocalDateTime, override val end: LocalDateTime) : PlanBlock
}

enum class UnplannedReason {
    /** Longer than any free gap in the day. */
    TOO_LONG,

    /** It would fit, but more important tasks used the time. */
    NO_TIME_LEFT,
}

data class UnplannedTask(val task: Task, val reason: UnplannedReason)

data class DayPlan(
    val date: LocalDate,
    val blocks: List<PlanBlock>,
    val unplanned: List<UnplannedTask>,
    /** Free time the planner could use, after fixed tasks, work hours and the current time. */
    val freeMinutes: Int,
) {
    val suggested: List<PlanBlock.Suggested> get() = blocks.filterIsInstance<PlanBlock.Suggested>()
    val plannedMinutes: Int get() = suggested.sumOf { it.minutes() }
}

fun PlanBlock.minutes(): Int = Duration.between(start, end).toMinutes().toInt()

data class PlanSettings(
    val rhythm: DayRhythm,
    val strategy: SchedulingStrategy,
    val breaks: Boolean,
    /** When false, the work window from the day rhythm is kept free. */
    val useWorkHours: Boolean,
)

/**
 * Suggests times for open tasks on one day. Pure and deterministic, so the same input always
 * gives the same plan, and it is unit-tested.
 *
 * How it works:
 * 1. The usable time is the awake window (wake to sleep, which may cross midnight), minus tasks
 *    that already have a time that day, minus work hours if [PlanSettings.useWorkHours] is off,
 *    and minus everything before "now" when planning today.
 * 2. Candidates are open tasks without a time that are overdue, due within [LOOKAHEAD_DAYS] days,
 *    or undated; overdue tasks that had a time are candidates too. Tasks with a time on a later
 *    day are appointments and are never moved.
 * 3. Candidates are ranked by the user's strategy.
 * 4. Walking through the free time from the start, each gap is filled with the best-ranked task
 *    that fits. With breaks on, a [BREAK_MINUTES] pause is added once planned work would run
 *    longer than [MAX_FOCUS_MINUTES] without one.
 */
object DayPlanner {
    const val DEFAULT_TASK_MINUTES = 30
    const val LOOKAHEAD_DAYS = 7L
    const val MAX_FOCUS_MINUTES = 90
    const val BREAK_MINUTES = 15
    private const val ROUND_TO_MINUTES = 5L

    /** Weekends are assumed free of work hours unless the user turns them on. */
    fun defaultUseWorkHours(date: LocalDate): Boolean =
        date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

    fun plan(tasks: List<Task>, date: LocalDate, now: LocalDateTime, settings: PlanSettings): DayPlan {
        val rhythm = settings.rhythm
        val dayStart = date.atTime(rhythm.wakeTime)
        val dayEnd = dayStart.plusMinutes(rhythm.awakeMinutes.toLong())

        val fixed = tasks
            .filter { it.isOpen && it.dueDate == date && it.dueTime != null }
            .map { task ->
                val start = date.atTime(task.dueTime!!)
                PlanBlock.Fixed(task, start, start.plusMinutes(task.durationMinutes().toLong()))
            }
            .sortedBy { it.start }

        val busy = buildList {
            fixed.forEach { add(it.start to it.end) }
            if (!settings.useWorkHours && rhythm.workMinutes > 0) {
                val workStart = dayStart.plusMinutes(DayRhythm.minutesBetween(rhythm.wakeTime, rhythm.workStart).toLong())
                add(workStart to workStart.plusMinutes(rhythm.workMinutes.toLong()))
            }
            val earliest = roundUp(now)
            if (earliest > dayStart) add(dayStart to earliest)
        }
        val free = subtract(dayStart, dayEnd, busy)
        val freeMinutes = free.sumOf { Duration.between(it.first, it.second).toMinutes() }.toInt()
        val longestGap = free.maxOfOrNull { Duration.between(it.first, it.second).toMinutes() } ?: 0L

        val fixedIds = fixed.map { it.task.id }.toSet()
        val waiting = rank(candidates(tasks, date, fixedIds), date, settings.strategy).toMutableList()

        val placed = mutableListOf<PlanBlock>()
        for ((gapStart, gapEnd) in free) {
            var cursor = gapStart
            var focusRun = 0L // minutes of planned work since the last pause
            while (waiting.isNotEmpty()) {
                val pick = waiting.firstOrNull { task ->
                    val needsBreak = settings.breaks && focusRun > 0 && focusRun + task.durationMinutes() > MAX_FOCUS_MINUTES
                    val start = if (needsBreak) cursor.plusMinutes(BREAK_MINUTES.toLong()) else cursor
                    !start.plusMinutes(task.durationMinutes().toLong()).isAfter(gapEnd)
                } ?: break
                val minutes = pick.durationMinutes().toLong()
                if (settings.breaks && focusRun > 0 && focusRun + minutes > MAX_FOCUS_MINUTES) {
                    val breakEnd = cursor.plusMinutes(BREAK_MINUTES.toLong())
                    placed += PlanBlock.Break(cursor, breakEnd)
                    cursor = breakEnd
                    focusRun = 0
                }
                val end = cursor.plusMinutes(minutes)
                placed += PlanBlock.Suggested(pick, cursor, end)
                cursor = end
                focusRun += minutes
                waiting.remove(pick)
            }
        }

        return DayPlan(
            date = date,
            blocks = (placed + fixed).sortedWith(compareBy<PlanBlock> { it.start }.thenBy { it.end }),
            unplanned = waiting.map { task ->
                UnplannedTask(task, if (task.durationMinutes() > longestGap) UnplannedReason.TOO_LONG else UnplannedReason.NO_TIME_LEFT)
            },
            freeMinutes = freeMinutes,
        )
    }

    private fun candidates(tasks: List<Task>, date: LocalDate, fixedIds: Set<Long>): List<Task> {
        val lastDay = date.plusDays(LOOKAHEAD_DAYS)
        return tasks.filter { task ->
            val due = task.dueDate
            task.isOpen &&
                task.id !in fixedIds &&
                (task.dueTime == null || (due != null && due < date)) &&
                (due == null || due <= lastDay)
        }
    }

    internal fun rank(tasks: List<Task>, date: LocalDate, strategy: SchedulingStrategy): List<Task> {
        val tieBreak = compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }.thenBy { it.createdAt }.thenBy { it.id }
        val comparator = when (strategy) {
            SchedulingStrategy.PRIORITY -> compareBy<Task> { it.priority.ordinal }.then(tieBreak)
            SchedulingStrategy.DEADLINE ->
                compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }.thenBy { it.priority.ordinal }.then(tieBreak)
            SchedulingStrategy.BALANCED ->
                compareByDescending<Task> { balancedScore(it, date) }.thenBy { it.priority.ordinal }.then(tieBreak)
        }
        return tasks.sortedWith(comparator)
    }

    /** Importance (10â€“40) plus closeness of the deadline (0â€“30). */
    internal fun balancedScore(task: Task, date: LocalDate): Int {
        val importance = when (task.priority) {
            Priority.URGENT -> 40
            Priority.HIGH -> 30
            Priority.MEDIUM -> 20
            Priority.LOW -> 10
        }
        val due = task.dueDate ?: return importance
        val urgency = when (ChronoUnit.DAYS.between(date, due)) {
            in Long.MIN_VALUE..0L -> 30
            1L -> 20
            in 2L..3L -> 10
            else -> 5
        }
        return importance + urgency
    }

    private fun roundUp(time: LocalDateTime): LocalDateTime {
        val truncated = time.truncatedTo(ChronoUnit.MINUTES)
        val extra = (ROUND_TO_MINUTES - truncated.minute % ROUND_TO_MINUTES) % ROUND_TO_MINUTES
        val rounded = truncated.plusMinutes(extra)
        return if (rounded < time) rounded.plusMinutes(ROUND_TO_MINUTES) else rounded
    }

    /** [start, end) minus every busy range, as sorted, non-empty free ranges. */
    private fun subtract(
        start: LocalDateTime,
        end: LocalDateTime,
        busy: List<Pair<LocalDateTime, LocalDateTime>>,
    ): List<Pair<LocalDateTime, LocalDateTime>> {
        val result = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
        var cursor = start
        for ((busyStart, busyEnd) in busy.sortedBy { it.first }) {
            if (busyEnd <= cursor) continue
            if (busyStart >= end) break
            if (busyStart > cursor) result += cursor to minOf(busyStart, end)
            if (busyEnd > cursor) cursor = busyEnd
            if (cursor >= end) break
        }
        if (cursor < end) result += cursor to end
        return result
    }
}

/** How long a task takes on the calendar: its estimate, or half an hour when not given. */
fun Task.durationMinutes(): Int = estimatedMinutes ?: DayPlanner.DEFAULT_TASK_MINUTES
