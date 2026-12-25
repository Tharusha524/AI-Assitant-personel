package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class DayRhythmTest {

    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test
    fun defaultsHaveNoIssues() {
        assertEquals(emptyList<DayRhythmIssue>(), DayRhythm().issues())
        assertEquals(16 * 60, DayRhythm().awakeMinutes)
        assertEquals(8 * 60, DayRhythm().workMinutes)
    }

    @Test
    fun minutesBetweenWrapsPastMidnight() {
        assertEquals(90, DayRhythm.minutesBetween(t(23, 30), t(1, 0)))
        assertEquals(0, DayRhythm.minutesBetween(t(8), t(8)))
        assertEquals(24 * 60 - 1, DayRhythm.minutesBetween(t(0, 1), t(0, 0)))
    }

    @Test
    fun lateSleeperIsAwakeAfterMidnight() {
        val rhythm = DayRhythm(wakeTime = t(10), sleepTime = t(2))
        assertTrue(rhythm.isAwakeAt(t(1, 30)))
        assertFalse(rhythm.isAwakeAt(t(2)))
        assertFalse(rhythm.isAwakeAt(t(9, 59)))
        assertEquals(16 * 60, rhythm.awakeMinutes)
    }

    @Test
    fun nightShiftInsideAwakeHoursIsValid() {
        val rhythm = DayRhythm(wakeTime = t(18), sleepTime = t(10), workStart = t(22), workEnd = t(6))
        assertEquals(emptyList<DayRhythmIssue>(), rhythm.issues())
        assertTrue(rhythm.isWorkingAt(t(3)))
        assertFalse(rhythm.isWorkingAt(t(6)))
    }

    @Test
    fun workStartingBeforeWakeIsReported() {
        val rhythm = DayRhythm(wakeTime = t(8), sleepTime = t(22), workStart = t(7), workEnd = t(15))
        assertEquals(listOf(DayRhythmIssue.WORK_OUTSIDE_AWAKE_HOURS), rhythm.issues())
    }

    @Test
    fun workEndingAfterSleepIsReported() {
        val rhythm = DayRhythm(wakeTime = t(7), sleepTime = t(22), workStart = t(14), workEnd = t(23))
        assertEquals(listOf(DayRhythmIssue.WORK_OUTSIDE_AWAKE_HOURS), rhythm.issues())
    }

    @Test
    fun equalTimesAreReported() {
        val rhythm = DayRhythm(wakeTime = t(7), sleepTime = t(7), workStart = t(9), workEnd = t(9))
        assertEquals(
            listOf(DayRhythmIssue.WAKE_EQUALS_SLEEP, DayRhythmIssue.NO_WORK_HOURS),
            rhythm.issues(),
        )
    }

    @Test
    fun minuteOfDayConvertsBothWays() {
        assertEquals(t(13, 45), minuteOfDayToLocalTime(t(13, 45).toMinuteOfDay()))
        assertEquals(0, t(0).toMinuteOfDay())
        assertEquals(1439, t(23, 59).toMinuteOfDay())
    }

    @Test(expected = IllegalArgumentException::class)
    fun minuteOfDayRejectsOutOfRange() {
        minuteOfDayToLocalTime(1440)
    }
}
