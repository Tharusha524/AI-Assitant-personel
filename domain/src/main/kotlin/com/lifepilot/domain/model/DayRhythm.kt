package com.lifepilot.domain.model

import java.time.LocalTime

/**
 * The user's usual day. Any window may cross midnight (for example sleep at 01:00,
 * or a night shift from 22:00 to 06:00).
 */
data class DayRhythm(
    val wakeTime: LocalTime = LocalTime.of(7, 0),
    val sleepTime: LocalTime = LocalTime.of(23, 0),
    val workStart: LocalTime = LocalTime.of(9, 0),
    val workEnd: LocalTime = LocalTime.of(17, 0),
) {
    val awakeMinutes: Int get() = minutesBetween(wakeTime, sleepTime)
    val workMinutes: Int get() = minutesBetween(workStart, workEnd)

    fun isAwakeAt(time: LocalTime): Boolean = isInWindow(time, wakeTime, sleepTime)
    fun isWorkingAt(time: LocalTime): Boolean = isInWindow(time, workStart, workEnd)

    /** Problems worth showing to the user. None of them blocks saving. */
    fun issues(): List<DayRhythmIssue> = buildList {
        if (wakeTime == sleepTime) add(DayRhythmIssue.WAKE_EQUALS_SLEEP)
        if (workStart == workEnd) add(DayRhythmIssue.NO_WORK_HOURS)
        if (wakeTime != sleepTime && workStart != workEnd && !workFitsInAwakeTime()) {
            add(DayRhythmIssue.WORK_OUTSIDE_AWAKE_HOURS)
        }
    }

    private fun workFitsInAwakeTime(): Boolean {
        val startOffset = minutesBetween(wakeTime, workStart)
        return startOffset + workMinutes <= awakeMinutes
    }

    companion object {
        private const val MINUTES_PER_DAY = 24 * 60

        /** Minutes from [start] forward to [end], wrapping past midnight. Equal times give 0. */
        fun minutesBetween(start: LocalTime, end: LocalTime): Int {
            val diff = end.toMinuteOfDay() - start.toMinuteOfDay()
            return if (diff < 0) diff + MINUTES_PER_DAY else diff
        }

        /** True when [time] is in the half-open window [start, end), wrapping past midnight. */
        fun isInWindow(time: LocalTime, start: LocalTime, end: LocalTime): Boolean {
            if (start == end) return false
            return minutesBetween(start, time) < minutesBetween(start, end)
        }
    }
}

enum class DayRhythmIssue { WAKE_EQUALS_SLEEP, NO_WORK_HOURS, WORK_OUTSIDE_AWAKE_HOURS }

fun LocalTime.toMinuteOfDay(): Int = hour * 60 + minute

fun minuteOfDayToLocalTime(minute: Int): LocalTime {
    require(minute in 0 until 24 * 60) { "minute of day out of range: $minute" }
    return LocalTime.of(minute / 60, minute % 60)
}
