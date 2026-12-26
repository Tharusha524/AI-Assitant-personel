package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class RemindersTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val day = LocalDate.of(2026, 12, 28)
    private val nine = LocalTime.of(9, 0)

    private fun at(date: LocalDate, time: LocalTime, z: ZoneId = zone) = date.atTime(time).atZone(z).toInstant()

    @Test
    fun triggerIsDueTimeMinusMinutes() {
        val task = testTask(1, due = day, time = nine, reminder = 10)
        assertEquals(at(day, LocalTime.of(8, 50)), task.reminderTrigger(zone))
        assertEquals(at(day, nine), testTask(2, due = day, time = nine, reminder = 0).reminderTrigger(zone))
    }

    @Test
    fun noTriggerWithoutDateTimeOrReminderOrWhenClosed() {
        assertNull(testTask(1, due = day, reminder = 10).reminderTrigger(zone))
        assertNull(testTask(2, due = day, time = nine).reminderTrigger(zone))
        assertNull(testTask(3, reminder = 10).reminderTrigger(zone))
        assertNull(testTask(4, due = day, time = nine, reminder = 10, status = TaskStatus.COMPLETED).reminderTrigger(zone))
        assertNull(testTask(5, due = day, time = nine, reminder = 10, status = TaskStatus.CANCELLED).reminderTrigger(zone))
    }

    @Test
    fun snoozeReplacesTheNormalTime() {
        val snooze = at(day, LocalTime.of(9, 30))
        assertEquals(snooze, testTask(1, due = day, time = nine, reminder = 10, snoozedUntil = snooze).reminderTrigger(zone))
    }

    @Test
    fun aTimeZoneChangeKeepsTheLocalTime() {
        val task = testTask(1, due = day, time = nine, reminder = 0)
        val london = ZoneId.of("Europe/London")
        assertEquals(at(day, nine, london), task.reminderTrigger(london))
    }

    @Test
    fun reminderBeforeADaylightSavingGapIsWorkedOutInRealTime() {
        // New York skips 02:00-03:00 on 8 March 2026. A task at 03:30 with a 60 minute reminder
        // fires one real hour earlier, at 01:30 local.
        val ny = ZoneId.of("America/New_York")
        val date = LocalDate.of(2026, 3, 8)
        val task = testTask(1, due = date, time = LocalTime.of(3, 30), reminder = 60)
        assertEquals(at(date, LocalTime.of(1, 30), ny), task.reminderTrigger(ny))
    }

    @Test
    fun planKeepsFutureSoonestFirstAndFindsMissedOnes() {
        val now = at(day, LocalTime.of(10, 0))
        val tasks = listOf(
            testTask(1, due = day, time = LocalTime.of(15, 0), reminder = 0),
            testTask(2, due = day, time = LocalTime.of(11, 0), reminder = 0),
            // Missed an hour ago and never shown: show now.
            testTask(3, due = day, time = nine, reminder = 0),
            // Missed but already shown: skip.
            testTask(4, due = day, time = nine, reminder = 0, lastReminderAt = at(day, nine)),
            // Missed a day ago: too old.
            testTask(5, due = day.minusDays(1), time = nine, reminder = 0),
        )
        val plan = ReminderPlanner.plan(tasks, now, zone)
        assertEquals(listOf(2L, 1L), plan.upcoming.map { it.taskId })
        assertEquals(listOf(3L), plan.missed.map { it.taskId })
    }

    @Test
    fun aReminderShownBeforeItsTaskWasMovedFiresAgain() {
        val now = at(day, LocalTime.of(8, 0))
        val task = testTask(1, due = day, time = nine, reminder = 0, lastReminderAt = at(day.minusDays(1), nine))
        assertEquals(listOf(1L), ReminderPlanner.plan(listOf(task), now, zone).upcoming.map { it.taskId })
    }

    @Test
    fun planIsCapped() {
        val now = at(day, LocalTime.MIDNIGHT)
        val tasks = (1L..250L).map { testTask(it, due = day.plusDays(it), time = nine, reminder = 0) }
        val plan = ReminderPlanner.plan(tasks, now, zone)
        assertEquals(ReminderPlanner.MAX_SCHEDULED, plan.upcoming.size)
        assertEquals(1L, plan.upcoming.first().taskId)
    }

    @Test
    fun snoozeOptions() {
        val rhythm = DayRhythm(wakeTime = LocalTime.of(7, 0))
        val now = at(day, LocalTime.of(21, 0))
        assertEquals(Duration.ofMinutes(10), Duration.between(now, SnoozeOption.TEN_MINUTES.until(now, zone, rhythm)))
        assertEquals(Duration.ofHours(1), Duration.between(now, SnoozeOption.ONE_HOUR.until(now, zone, rhythm)))
        assertEquals(at(day.plusDays(1), LocalTime.of(7, 0)), SnoozeOption.TOMORROW.until(now, zone, rhythm))
    }

    @Test
    fun tomorrowAfterMidnightMeansThisMorning() {
        val rhythm = DayRhythm(wakeTime = LocalTime.of(7, 0))
        val oneAm = at(day, LocalTime.of(1, 0))
        assertEquals(at(day, LocalTime.of(7, 0)), SnoozeOption.TOMORROW.until(oneAm, zone, rhythm))
        // Just before waking, the next morning is meant, not 30 minutes from now.
        val early = at(day, LocalTime.of(6, 30))
        assertEquals(at(day.plusDays(1), LocalTime.of(7, 0)), SnoozeOption.TOMORROW.until(early, zone, rhythm))
    }
}
