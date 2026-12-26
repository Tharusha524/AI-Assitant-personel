package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class TodayWidgetStateTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 26)
    private val now = LocalDateTime.of(today, LocalTime.of(10, 0)).atZone(zone).toInstant()

    @Test
    fun lockedAppShowsNoTasks() {
        val state = TodayWidgetState.from(listOf(testTask(1, due = today)), lockEnabled = true, now = now, zone = zone)
        assertEquals(TodayWidgetState.Locked, state)
    }

    @Test
    fun showsOverdueAndTodayButNotLaterOrUndated() {
        val tasks = listOf(
            testTask(1, due = today.minusDays(1)),
            testTask(2, due = today, time = LocalTime.of(9, 0)),
            testTask(3, due = today, time = LocalTime.of(15, 0)),
            testTask(4, due = today.plusDays(1)),
            testTask(5),
            testTask(6, due = today, status = TaskStatus.CANCELLED),
        )
        val state = TodayWidgetState.from(tasks, lockEnabled = false, now = now, zone = zone) as TodayWidgetState.Tasks

        assertEquals(listOf(1L, 2L, 3L), state.rows.map { it.taskId })
        assertTrue(state.rows[0].overdue)
        assertNull(state.rows[0].time) // an overdue day's time would be misleading next to today's
        assertTrue(state.rows[1].overdue) // 9:00 has passed at 10:00
        assertFalse(state.rows[2].overdue)
        assertEquals(LocalTime.of(15, 0), state.rows[2].time)
        assertEquals(0, state.moreCount)
    }

    @Test
    fun longListIsCutAndCountsTheRest() {
        val tasks = (1L..12L).map { testTask(it, due = today) }
        val state = TodayWidgetState.from(tasks, lockEnabled = false, now = now, zone = zone) as TodayWidgetState.Tasks
        assertEquals(TodayWidgetState.MAX_ROWS, state.rows.size)
        assertEquals(12 - TodayWidgetState.MAX_ROWS, state.moreCount)
        assertEquals(12, state.plannedToday)
    }

    @Test
    fun sameTasksGiveEqualStateSoTheWidgetIsNotRedrawn() {
        val tasks = listOf(testTask(1, due = today))
        assertEquals(
            TodayWidgetState.from(tasks, lockEnabled = false, now = now, zone = zone),
            TodayWidgetState.from(tasks, lockEnabled = false, now = now.plusSeconds(60), zone = zone),
        )
    }
}
