package com.lifepilot.domain.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class FocusKind { FOCUS, BREAK }

/**
 * One focus or break period. A running session has no [endedAt]. If the app was not running
 * when it ended, it still counts as finished at [plannedEnd] (see [isFinished]).
 */
data class FocusSession(
    val id: Long,
    val kind: FocusKind,
    val taskId: Long?,
    val startedAt: Instant,
    val plannedMinutes: Int,
    val endedAt: Instant?,
    /** True when it ran to the end; false when stopped early. */
    val completed: Boolean,
) {
    val plannedEnd: Instant get() = startedAt.plus(Duration.ofMinutes(plannedMinutes.toLong()))

    fun isFinished(now: Instant): Boolean = endedAt != null || !now.isBefore(plannedEnd)

    fun remaining(now: Instant): Duration =
        if (isFinished(now)) Duration.ZERO else Duration.between(now, plannedEnd)

    /** Minutes actually spent, never more than planned. */
    fun actualMinutes(now: Instant): Long {
        val end = endedAt ?: minOf(now, plannedEnd)
        return Duration.between(startedAt, end).toMinutes().coerceIn(0, plannedMinutes.toLong())
    }
}

data class FocusStats(val todayMinutes: Long, val weekMinutes: Long, val sessionsToday: Int) {
    companion object {
        /** Only focus time counts (not breaks). Sessions are counted on the day they started. */
        fun of(sessions: List<FocusSession>, now: Instant, zone: ZoneId, weekStart: LocalDate): FocusStats {
            val today = now.atZone(zone).toLocalDate()
            val focus = sessions.filter { it.kind == FocusKind.FOCUS }
            fun day(s: FocusSession) = s.startedAt.atZone(zone).toLocalDate()
            val todays = focus.filter { day(it) == today }
            return FocusStats(
                todayMinutes = todays.sumOf { it.actualMinutes(now) },
                weekMinutes = focus.filter { day(it) in weekStart..today }.sumOf { it.actualMinutes(now) },
                sessionsToday = todays.count { it.completed || it.isFinished(now) && it.endedAt == null },
            )
        }

        /** Focus minutes per task, for the task editor and analytics. */
        fun minutesByTask(sessions: List<FocusSession>, now: Instant): Map<Long, Long> =
            sessions.filter { it.kind == FocusKind.FOCUS && it.taskId != null }
                .groupBy { it.taskId!! }
                .mapValues { (_, list) -> list.sumOf { it.actualMinutes(now) } }
    }
}
