package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CalendarEntriesTest {

    private val today = LocalDate.of(2026, 12, 28) // Monday

    @Test
    fun tasksAppearOnTheirDueDateInRangeOnly() {
        val tasks = listOf(
            testTask(1, due = today),
            testTask(2, due = today.plusDays(3)),
            testTask(3, due = today.plusDays(30)),
            testTask(4),
            testTask(5, due = today, status = TaskStatus.CANCELLED),
        )
        val entries = tasks.calendarEntries(today, today.plusDays(6), today)
        assertEquals(listOf(1L to today, 2L to today.plusDays(3)), entries.map { it.task.id to it.date })
        assertTrue(entries.none { it.isRepeat })
    }

    @Test
    fun completedTasksStayVisible() {
        val entries = listOf(testTask(1, due = today, status = TaskStatus.COMPLETED)).calendarEntries(today, today, today)
        assertEquals(1, entries.size)
    }

    @Test
    fun repeatingTasksShowFutureOccurrences() {
        val weekly = testTask(1, due = today, recurrence = Recurrence(RecurrenceFrequency.WEEKLY))
        val entries = listOf(weekly).calendarEntries(today, today.plusDays(21), today)
        assertEquals(
            listOf(today to false, today.plusDays(7) to true, today.plusDays(14) to true, today.plusDays(21) to true),
            entries.map { it.date to it.isRepeat },
        )
    }

    @Test
    fun overdueRepeatingTaskOnlyProjectsAfterToday() {
        val daily = testTask(1, due = today.minusDays(3), recurrence = Recurrence(RecurrenceFrequency.DAILY))
        val entries = listOf(daily).calendarEntries(today.minusDays(5), today.plusDays(2), today)
        assertEquals(
            listOf(today.minusDays(3) to false, today.plusDays(1) to true, today.plusDays(2) to true),
            entries.map { it.date to it.isRepeat },
        )
    }

    @Test
    fun completedRepeatingTaskDoesNotProject() {
        val done = testTask(1, due = today, status = TaskStatus.COMPLETED, recurrence = Recurrence(RecurrenceFrequency.DAILY))
        assertEquals(1, listOf(done).calendarEntries(today, today.plusDays(10), today).size)
    }

    @Test
    fun repeatsAreCappedPerTask() {
        val daily = testTask(1, due = today, recurrence = Recurrence(RecurrenceFrequency.DAILY))
        val entries = listOf(daily).calendarEntries(today, today.plusYears(5), today)
        assertEquals(1 + MAX_REPEATS_PER_TASK, entries.size)
    }

    @Test
    fun eachDayIsSortedTimedFirst() {
        val tasks = listOf(
            testTask(1, due = today),
            testTask(2, due = today, time = LocalTime.of(15, 0)),
            testTask(3, due = today, time = LocalTime.of(9, 0)),
        )
        assertEquals(listOf(3L, 2L, 1L), tasks.calendarEntries(today, today, today).map { it.task.id })
    }
}
