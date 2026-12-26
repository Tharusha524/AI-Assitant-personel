package com.lifepilot.domain.model

import java.time.LocalDate

/**
 * One task on one calendar day. [isRepeat] marks a future occurrence of a repeating task: it is
 * worked out for display and does not exist in the database until the one before it is done.
 */
data class CalendarEntry(val task: Task, val date: LocalDate, val isRepeat: Boolean)

/** Most future occurrences shown for one repeating task, so a daily task cannot flood a year. */
const val MAX_REPEATS_PER_TASK = 400

/**
 * Tasks with a due date between [from] and [to] (both included), plus the future occurrences of
 * open repeating tasks. Cancelled tasks are left out. Each day is sorted like the task list.
 *
 * Occurrences are only shown after [today]: completing an overdue repeating task skips straight
 * to the first date after today (see [Recurrence.nextOccurrence]), so earlier ones never happen.
 */
fun List<Task>.calendarEntries(from: LocalDate, to: LocalDate, today: LocalDate): List<CalendarEntry> {
    if (to < from) return emptyList()
    val entries = mutableListOf<CalendarEntry>()
    for (task in this) {
        val due = task.dueDate ?: continue
        if (task.status == TaskStatus.CANCELLED) continue
        if (due in from..to) entries += CalendarEntry(task, due, isRepeat = false)

        val recurrence = task.recurrence
        if (task.isOpen && recurrence != null && recurrence.isValid) {
            var next = recurrence.nextAfter(due)
            var count = 0
            while (next <= to && count < MAX_REPEATS_PER_TASK) {
                if (next >= from && next > today) entries += CalendarEntry(task, next, isRepeat = true)
                next = recurrence.nextAfter(next)
                count++
            }
        }
    }
    return entries.sortedWith(compareBy<CalendarEntry> { it.date }.thenBy(byDueDate) { it.task })
}
