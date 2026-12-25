package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate

class RecurrenceTest {

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun dailyAndEveryThreeDays() {
        assertEquals(d(2027, 1, 1), Recurrence(RecurrenceFrequency.DAILY).nextAfter(d(2026, 12, 31)))
        assertEquals(d(2027, 1, 3), Recurrence(RecurrenceFrequency.DAILY, interval = 3).nextAfter(d(2026, 12, 31)))
    }

    @Test
    fun weeklyWithoutDaysKeepsWeekday() {
        // 2026-12-25 is a Friday.
        assertEquals(d(2027, 1, 1), Recurrence(RecurrenceFrequency.WEEKLY).nextAfter(d(2026, 12, 25)))
        assertEquals(d(2027, 1, 8), Recurrence(RecurrenceFrequency.WEEKLY, interval = 2).nextAfter(d(2026, 12, 25)))
    }

    @Test
    fun weeklyOnChosenDaysPicksNextDayInSameWeek() {
        val r = Recurrence(RecurrenceFrequency.WEEKLY, daysOfWeek = setOf(MONDAY, WEDNESDAY, FRIDAY))
        // Monday 2026-12-21 -> Wednesday 2026-12-23
        assertEquals(d(2026, 12, 23), r.nextAfter(d(2026, 12, 21)))
        // Friday 2026-12-25 -> next Monday 2026-12-28
        assertEquals(d(2026, 12, 28), r.nextAfter(d(2026, 12, 25)))
    }

    @Test
    fun everyTwoWeeksOnChosenDaysSkipsAWeek() {
        val r = Recurrence(RecurrenceFrequency.WEEKLY, interval = 2, daysOfWeek = setOf(MONDAY, THURSDAY))
        // Monday 2026-12-21 -> Thursday 2026-12-24 (same week)
        assertEquals(d(2026, 12, 24), r.nextAfter(d(2026, 12, 21)))
        // Thursday 2026-12-24 -> Monday two weeks on: 2027-01-04
        assertEquals(d(2027, 1, 4), r.nextAfter(d(2026, 12, 24)))
    }

    @Test
    fun monthlyOnThe31stDoesNotDrift() {
        val r = Recurrence(RecurrenceFrequency.MONTHLY, dayOfMonth = 31)
        val feb = r.nextAfter(d(2027, 1, 31))
        assertEquals(d(2027, 2, 28), feb)
        assertEquals(d(2027, 3, 31), r.nextAfter(feb))
    }

    @Test
    fun monthlyInLeapYear() {
        assertEquals(d(2028, 2, 29), Recurrence(RecurrenceFrequency.MONTHLY, dayOfMonth = 30).nextAfter(d(2028, 1, 30)))
    }

    @Test
    fun yearly() {
        assertEquals(d(2027, 12, 25), Recurrence(RecurrenceFrequency.YEARLY).nextAfter(d(2026, 12, 25)))
    }

    @Test
    fun completingAnOverdueTaskSchedulesTheNextFutureOccurrence() {
        val r = Recurrence(RecurrenceFrequency.DAILY)
        val today = d(2026, 12, 25)
        assertEquals(d(2026, 12, 26), r.nextOccurrence(due = d(2026, 12, 10), today = today))
    }

    @Test
    fun completingEarlyKeepsTheSeries() {
        val r = Recurrence(RecurrenceFrequency.WEEKLY)
        // Due next Friday, completed today: next one is the Friday after.
        assertEquals(d(2027, 1, 8), r.nextOccurrence(due = d(2027, 1, 1), today = d(2026, 12, 25)))
    }

    @Test
    fun validity() {
        assertTrue(Recurrence(RecurrenceFrequency.DAILY).isValid)
        assertFalse(Recurrence(RecurrenceFrequency.DAILY, interval = 0).isValid)
        assertFalse(Recurrence(RecurrenceFrequency.DAILY, interval = 366).isValid)
        assertFalse(Recurrence(RecurrenceFrequency.DAILY, daysOfWeek = setOf(MONDAY)).isValid)
        assertFalse(Recurrence(RecurrenceFrequency.WEEKLY, dayOfMonth = 3).isValid)
        assertFalse(Recurrence(RecurrenceFrequency.MONTHLY, dayOfMonth = 32).isValid)
    }
}
