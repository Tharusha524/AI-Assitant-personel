package com.lifepilot.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.min

enum class RecurrenceFrequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/**
 * How a task repeats. "Custom" repeats are the same model with an interval above 1 or
 * chosen weekdays (for example every 2 weeks on Monday and Thursday).
 */
data class Recurrence(
    val frequency: RecurrenceFrequency,
    val interval: Int = 1,
    /** Only for WEEKLY. Empty means "the same weekday as the due date". */
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    /** Only for MONTHLY. Keeps "the 31st" from drifting to the 28th after February. */
    val dayOfMonth: Int? = null,
) {
    val isValid: Boolean
        get() = interval in 1..MAX_INTERVAL &&
            (dayOfMonth == null || (frequency == RecurrenceFrequency.MONTHLY && dayOfMonth in 1..31)) &&
            (daysOfWeek.isEmpty() || frequency == RecurrenceFrequency.WEEKLY)

    /** The next date in the series strictly after [date]. */
    fun nextAfter(date: LocalDate): LocalDate = when (frequency) {
        RecurrenceFrequency.DAILY -> date.plusDays(interval.toLong())
        RecurrenceFrequency.WEEKLY ->
            if (daysOfWeek.isEmpty()) date.plusWeeks(interval.toLong()) else nextChosenWeekday(date)
        RecurrenceFrequency.MONTHLY -> {
            val target = date.plusMonths(interval.toLong())
            val day = dayOfMonth ?: date.dayOfMonth
            target.withDayOfMonth(min(day, target.lengthOfMonth()))
        }
        RecurrenceFrequency.YEARLY -> date.plusYears(interval.toLong())
    }

    /**
     * Due date of the next occurrence after one due on [due] is completed. It is always after
     * [today], so finishing an old overdue task does not create another overdue task.
     */
    fun nextOccurrence(due: LocalDate, today: LocalDate): LocalDate {
        var next = nextAfter(due)
        var steps = 0
        while (next <= today && steps < MAX_CATCH_UP_STEPS) {
            next = nextAfter(next)
            steps++
        }
        return next
    }

    private fun nextChosenWeekday(date: LocalDate): LocalDate {
        val days = daysOfWeek.sortedBy { it.value }
        days.firstOrNull { it.value > date.dayOfWeek.value }?.let {
            return date.plusDays((it.value - date.dayOfWeek.value).toLong())
        }
        // No chosen day left this week (weeks start on Monday): jump ahead by the interval.
        val mondayOfNextRun = date.minusDays((date.dayOfWeek.value - 1).toLong()).plusWeeks(interval.toLong())
        return mondayOfNextRun.plusDays((days.first().value - 1).toLong())
    }

    companion object {
        const val MAX_INTERVAL = 365
        private const val MAX_CATCH_UP_STEPS = 100_000
    }
}
