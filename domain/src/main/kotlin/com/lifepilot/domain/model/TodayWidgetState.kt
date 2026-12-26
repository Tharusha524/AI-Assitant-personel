package com.lifepilot.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * What the "Today" home screen widget shows. Kept here, free of Android, so the rules can be
 * tested on the computer. The widget redraws only when this value changes.
 */
sealed interface TodayWidgetState {
    /** The app lock is on: task titles must not appear on the home screen. */
    data object Locked : TodayWidgetState

    data class Tasks(
        val completedToday: Int,
        val plannedToday: Int,
        /** Open tasks due today or overdue, most urgent first, at most [MAX_ROWS]. */
        val rows: List<Row>,
        /** Tasks due today that did not fit in [rows]. */
        val moreCount: Int,
    ) : TodayWidgetState

    data class Row(val taskId: Long, val title: String, val time: LocalTime?, val overdue: Boolean, val priority: Priority)

    companion object {
        /** At most this many rows; the widget shows as many as fit its size and counts the rest. */
        const val MAX_ROWS = 8

        fun from(tasks: List<Task>, lockEnabled: Boolean, now: Instant, zone: ZoneId): TodayWidgetState {
            if (lockEnabled) return Locked
            val local = now.atZone(zone)
            val today: LocalDate = local.toLocalDate()
            val time = local.toLocalTime()
            val summary = DailySummary.from(tasks, today, time, zone)
            val rows = summary.dueToday.take(MAX_ROWS).map {
                Row(
                    taskId = it.id,
                    title = it.title,
                    time = it.dueTime.takeIf { _ -> it.dueDate == today },
                    overdue = it.isOverdue(today, time),
                    priority = it.priority,
                )
            }
            return Tasks(
                completedToday = summary.completedToday,
                plannedToday = summary.plannedToday,
                rows = rows,
                moreCount = summary.dueToday.size - rows.size,
            )
        }
    }
}
