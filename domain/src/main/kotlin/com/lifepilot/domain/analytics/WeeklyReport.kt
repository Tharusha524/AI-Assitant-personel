package com.lifepilot.domain.analytics

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** When the weekly summary notification goes out: the evening of the week's last day. */
object WeeklyReport {
    val TIME: LocalTime = LocalTime.of(19, 0)

    /** The next last-day-of-the-week at [TIME], strictly after [now]. */
    fun nextAt(now: ZonedDateTime, firstDayOfWeek: DayOfWeek): ZonedDateTime {
        val lastDay = now.toLocalDate().with(TemporalAdjusters.nextOrSame(firstDayOfWeek.minus(1)))
        val at = lastDay.atTime(TIME).atZone(now.zone)
        return if (at.isAfter(now)) at else lastDay.plusWeeks(1).atTime(TIME).atZone(now.zone)
    }

    /** A week with nothing recorded gets no notification. */
    fun worthSending(report: PeriodReport): Boolean = !report.isEmpty
}
