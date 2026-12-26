package com.lifepilot.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class HabitFrequency {
    DAILY,

    /** Only on [HabitSchedule.days]. */
    WEEKDAYS,

    /** Any [HabitSchedule.timesPerWeek] days of the week. */
    TIMES_PER_WEEK,
}

data class HabitSchedule(
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    val days: Set<DayOfWeek> = emptySet(),
    val timesPerWeek: Int = 1,
) {
    val isValid: Boolean get() = when (frequency) {
        HabitFrequency.DAILY -> true
        HabitFrequency.WEEKDAYS -> days.isNotEmpty()
        HabitFrequency.TIMES_PER_WEEK -> timesPerWeek in 1..7
    }

    /** Whether the habit is expected on [date]. "Times per week" habits may be done any day. */
    fun isScheduledOn(date: LocalDate): Boolean = when (frequency) {
        HabitFrequency.DAILY, HabitFrequency.TIMES_PER_WEEK -> true
        HabitFrequency.WEEKDAYS -> date.dayOfWeek in days
    }
}

data class Habit(
    val id: Long,
    val title: String,
    val schedule: HabitSchedule,
    /** Daily reminder time, or null for no reminder. */
    val reminderTime: LocalTime?,
    val colorArgb: Int?,
    val createdAt: Instant,
    val archived: Boolean,
    /** Days the habit was done. */
    val checks: Set<LocalDate>,
    /** Last reminder shown, so it is not shown twice. */
    val lastReminderAt: Instant? = null,
) {
    fun toDraft() = HabitDraft(title, schedule, reminderTime, colorArgb)
}

data class HabitDraft(
    val title: String,
    val schedule: HabitSchedule = HabitSchedule(),
    val reminderTime: LocalTime? = null,
    val colorArgb: Int? = null,
) {
    fun normalized() = copy(title = title.trim())

    fun validate(): List<HabitDraftError> = buildList {
        if (title.isBlank()) add(HabitDraftError.TITLE_BLANK)
        if (title.length > TaskDraft.MAX_TITLE) add(HabitDraftError.TITLE_TOO_LONG)
        if (!schedule.isValid) add(HabitDraftError.SCHEDULE_INVALID)
    }
}

enum class HabitDraftError { TITLE_BLANK, TITLE_TOO_LONG, SCHEDULE_INVALID }

class InvalidHabitException(val errors: List<HabitDraftError>) : IllegalArgumentException("Invalid habit: $errors")

/**
 * Streaks and rates for one habit. Pure, so every rule is unit-tested.
 *
 * - Daily and weekday habits count days in a row; days the habit is not scheduled are skipped.
 * - "Times per week" habits count weeks in a row that reached the target.
 * - Today (or this week) not done yet does not break a streak: the day is not over.
 * - Nothing before the day the habit was created counts against it.
 */
data class HabitStats(
    val currentStreak: Int,
    val bestStreak: Int,
    /** Share of scheduled days (or weekly targets) met in the last [RATE_DAYS] days, 0..1. */
    val completionRate: Float,
    val doneToday: Boolean,
    val scheduledToday: Boolean,
    /** Done this week, for "times per week" habits. */
    val doneThisWeek: Int,
) {
    companion object {
        const val RATE_DAYS = 30

        fun of(habit: Habit, today: LocalDate, created: LocalDate, firstDayOfWeek: DayOfWeek): HabitStats {
            val schedule = habit.schedule
            val checks = habit.checks
            val weekStart = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            val doneThisWeek = checks.count { it >= weekStart && it <= today }
            val start = minOf(created, checks.minOrNull() ?: created)
            return if (schedule.frequency == HabitFrequency.TIMES_PER_WEEK) {
                weekly(schedule.timesPerWeek, checks, today, start, firstDayOfWeek, doneThisWeek)
            } else {
                daily(schedule, checks, today, start, doneThisWeek)
            }
        }

        private fun daily(schedule: HabitSchedule, checks: Set<LocalDate>, today: LocalDate, start: LocalDate, doneThisWeek: Int): HabitStats {
            // Current streak: walk back from today over scheduled days.
            var current = 0
            var day = today
            if (schedule.isScheduledOn(today) && today !in checks) day = today.minusDays(1)
            while (day >= start) {
                if (schedule.isScheduledOn(day)) {
                    if (day in checks) current++ else break
                }
                day = day.minusDays(1)
            }
            // Best streak: walk forward through all history.
            var best = 0
            var run = 0
            day = start
            while (day <= today) {
                if (schedule.isScheduledOn(day)) {
                    if (day in checks) {
                        run++
                        best = maxOf(best, run)
                    } else if (day != today) {
                        run = 0
                    }
                }
                day = day.plusDays(1)
            }
            // Rate over the last 30 days (only since the start), today counted only once done.
            val from = maxOf(start, today.minusDays(RATE_DAYS - 1L))
            var scheduled = 0
            var done = 0
            day = from
            while (day <= today) {
                if (schedule.isScheduledOn(day) && (day != today || day in checks)) {
                    scheduled++
                    if (day in checks) done++
                }
                day = day.plusDays(1)
            }
            return HabitStats(
                currentStreak = current,
                bestStreak = maxOf(best, current),
                completionRate = if (scheduled == 0) 0f else done.toFloat() / scheduled,
                doneToday = today in checks,
                scheduledToday = schedule.isScheduledOn(today),
                doneThisWeek = doneThisWeek,
            )
        }

        private fun weekly(target: Int, checks: Set<LocalDate>, today: LocalDate, start: LocalDate, firstDay: DayOfWeek, doneThisWeek: Int): HabitStats {
            fun weekStartOf(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(firstDay))
            fun countIn(weekStart: LocalDate) = checks.count { it >= weekStart && it < weekStart.plusWeeks(1) }
            val thisWeek = weekStartOf(today)
            val firstWeek = weekStartOf(start)

            var current = if (countIn(thisWeek) >= target) 1 else 0
            var week = thisWeek.minusWeeks(1)
            while (week >= firstWeek && countIn(week) >= target) {
                current++
                week = week.minusWeeks(1)
            }
            var best = 0
            var run = 0
            week = firstWeek
            while (week <= thisWeek) {
                if (countIn(week) >= target) {
                    run++
                    best = maxOf(best, run)
                } else if (week != thisWeek) {
                    run = 0
                }
                week = week.plusWeeks(1)
            }
            // Rate: finished weeks in the last 30 days, plus this week once its target is met.
            val fromWeek = maxOf(firstWeek, weekStartOf(today.minusDays(RATE_DAYS - 1L)))
            var possible = 0
            var met = 0
            week = fromWeek
            while (week <= thisWeek) {
                val count = countIn(week)
                if (week != thisWeek || count >= target) {
                    possible += target
                    met += minOf(count, target)
                }
                week = week.plusWeeks(1)
            }
            return HabitStats(
                currentStreak = current,
                bestStreak = maxOf(best, current),
                completionRate = if (possible == 0) 0f else met.toFloat() / possible,
                doneToday = today in checks,
                scheduledToday = doneThisWeek < target || today in checks,
                doneThisWeek = doneThisWeek,
            )
        }
    }
}

/**
 * When a habit's reminder fires next: the next day the habit is still wanted, at its reminder
 * time, strictly after [now]. Done days are skipped; a "times per week" habit is not reminded
 * once the week's target is met. Looks at most two weeks ahead.
 */
fun Habit.nextReminder(now: java.time.ZonedDateTime, firstDayOfWeek: DayOfWeek): Instant? {
    val time = reminderTime ?: return null
    if (archived || !schedule.isValid) return null
    val zone = now.zone
    for (offset in 0L..14L) {
        val date = now.toLocalDate().plusDays(offset)
        if (date in checks || !schedule.isScheduledOn(date)) continue
        if (schedule.frequency == HabitFrequency.TIMES_PER_WEEK) {
            val weekStart = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            val done = checks.count { it >= weekStart && it < weekStart.plusWeeks(1) }
            if (done >= schedule.timesPerWeek) continue
        }
        val at = date.atTime(time).atZone(zone)
        if (at.isAfter(now)) return at.toInstant()
    }
    return null
}

