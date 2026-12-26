package com.lifepilot.feature.calendar

import com.lifepilot.domain.model.CalendarEntry
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class CalendarRangeTest {

    private val today = LocalDate.of(2026, 12, 26) // Saturday

    @Test
    fun weekFollowsTheChosenFirstDay() {
        assertEquals(LocalDate.of(2026, 12, 21) to LocalDate.of(2026, 12, 27), visibleRange(CalendarMode.WEEK, today, today, DayOfWeek.MONDAY))
        assertEquals(LocalDate.of(2026, 12, 20) to LocalDate.of(2026, 12, 26), visibleRange(CalendarMode.WEEK, today, today, DayOfWeek.SUNDAY))
        assertEquals(today to LocalDate.of(2027, 1, 1), visibleRange(CalendarMode.WEEK, today, today, DayOfWeek.SATURDAY))
    }

    @Test
    fun monthGridIsSixWeeksStartingOnTheFirstDay() {
        val (from, to) = visibleRange(CalendarMode.MONTH, today, today, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 11, 30), from)
        assertEquals(from.plusDays(41), to)
        // February 2027 starts on a Monday: the grid starts on the 1st itself.
        assertEquals(LocalDate.of(2027, 2, 1), visibleRange(CalendarMode.MONTH, LocalDate.of(2027, 2, 14), today, DayOfWeek.MONDAY).first)
    }

    @Test
    fun dayAndAgendaRanges() {
        assertEquals(today to today, visibleRange(CalendarMode.DAY, today, today, DayOfWeek.MONDAY))
        assertEquals(today to today.plusDays(AGENDA_DAYS), visibleRange(CalendarMode.AGENDA, today.plusDays(40), today, DayOfWeek.MONDAY))
    }

    @Test
    fun stepping() {
        assertEquals(LocalDate.of(2027, 1, 31), step(CalendarMode.MONTH, LocalDate.of(2026, 12, 31), forward = true))
        assertEquals(LocalDate.of(2027, 2, 28), step(CalendarMode.MONTH, LocalDate.of(2027, 1, 31), forward = true))
        assertEquals(today.minusWeeks(1), step(CalendarMode.WEEK, today, forward = false))
        assertEquals(today.plusDays(1), step(CalendarMode.DAY, today, forward = true))
        assertEquals(today, step(CalendarMode.AGENDA, today, forward = true))
    }

    @Test
    fun overlappingBlocksShareTheWidth() {
        val a = entry(1, LocalTime.of(9, 0), 60)
        val b = entry(2, LocalTime.of(9, 30), 30)
        val c = entry(3, LocalTime.of(9, 45), 30) // overlaps both: a third lane
        val d = entry(4, LocalTime.of(10, 15), 30) // starts as c ends, after a and b: own group, full width
        val lanes = layoutLanes(listOf(d, c, b, a))
        assertEquals(0 to 3, lanes[a])
        assertEquals(1 to 3, lanes[b])
        assertEquals(2 to 3, lanes[c])
        assertEquals(0 to 1, lanes[d])
    }

    private fun entry(id: Long, time: LocalTime, minutes: Int) = CalendarEntry(
        Task(
            id = id, title = "T$id", description = "", category = null, priority = Priority.MEDIUM,
            status = TaskStatus.NOT_STARTED, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
            dueDate = today, dueTime = time, estimatedMinutes = minutes, completedAt = null,
            reminderMinutesBefore = null, recurrence = null, postponedCount = 0, subtasks = emptyList(), tags = emptyList(),
        ),
        today,
        isRepeat = false,
    )
}
