package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TaskQueryTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 25)
    private val noon = LocalTime.NOON

    private fun task(
        id: Long,
        title: String = "Task $id",
        status: TaskStatus = TaskStatus.NOT_STARTED,
        priority: Priority = Priority.MEDIUM,
        due: LocalDate? = null,
        time: LocalTime? = null,
        completedAt: Instant? = null,
        category: Category? = null,
        tags: List<String> = emptyList(),
        created: Long = id,
    ) = Task(
        id = id, title = title, description = "", category = category, priority = priority, status = status,
        createdAt = Instant.ofEpochSecond(created), updatedAt = Instant.ofEpochSecond(created),
        dueDate = due, dueTime = time, estimatedMinutes = null, completedAt = completedAt,
        reminderMinutesBefore = null, recurrence = null, postponedCount = 0, subtasks = emptyList(),
        tags = tags.mapIndexed { i, n -> Tag(i.toLong(), n) },
    )

    @Test
    fun overdueRules() {
        assertTrue(task(1, due = today.minusDays(1)).isOverdue(today, noon))
        assertTrue(task(2, due = today, time = LocalTime.of(9, 0)).isOverdue(today, noon))
        assertFalse(task(3, due = today).isOverdue(today, noon))
        assertFalse(task(4, due = today, time = LocalTime.of(15, 0)).isOverdue(today, noon))
        assertFalse(task(5, due = today.minusDays(1), status = TaskStatus.COMPLETED).isOverdue(today, noon))
    }

    @Test
    fun viewsSplitTasksCorrectly() {
        val tasks = listOf(
            task(1, due = today.minusDays(2)),
            task(2, due = today),
            task(3, due = today.plusDays(1)),
            task(4),
            task(5, status = TaskStatus.COMPLETED),
            task(6, status = TaskStatus.CANCELLED),
        )
        fun ids(view: TaskView) = tasks.applyFilter(TaskFilter(view = view), today).map { it.id }.toSet()
        assertEquals(setOf(1L, 2L, 3L, 4L), ids(TaskView.OPEN))
        assertEquals(setOf(1L, 2L), ids(TaskView.TODAY))
        assertEquals(setOf(3L), ids(TaskView.UPCOMING))
        assertEquals(setOf(5L), ids(TaskView.COMPLETED))
        assertEquals(6, ids(TaskView.ALL).size)
    }

    @Test
    fun dueDateSortPutsTimedFirstAndUndatedLast() {
        val tasks = listOf(
            task(1),
            task(2, due = today),
            task(3, due = today, time = LocalTime.of(8, 0)),
            task(4, due = today.minusDays(1)),
        )
        assertEquals(listOf(4L, 3L, 2L, 1L), tasks.applyFilter(TaskFilter(), today).map { it.id })
    }

    @Test
    fun prioritySortThenDueDate() {
        val tasks = listOf(
            task(1, priority = Priority.LOW, due = today),
            task(2, priority = Priority.URGENT, due = today.plusDays(3)),
            task(3, priority = Priority.URGENT, due = today),
        )
        val sorted = tasks.applyFilter(TaskFilter(sort = TaskSort.PRIORITY), today).map { it.id }
        assertEquals(listOf(3L, 2L, 1L), sorted)
    }

    @Test
    fun searchLooksAtTitleTagsAndCategory() {
        val uni = Category(1, "University", null)
        val tasks = listOf(
            task(1, title = "Write lab report"),
            task(2, title = "Call mum", tags = listOf("family")),
            task(3, title = "Pay fees", category = uni),
        )
        fun search(q: String) = tasks.applyFilter(TaskFilter(query = q), today).map { it.id }
        assertEquals(listOf(1L), search("LAB"))
        assertEquals(listOf(2L), search("fam"))
        assertEquals(listOf(3L), search("univ"))
        assertEquals(emptyList<Long>(), search("zzz"))
    }

    @Test
    fun priorityCategoryAndTagFilters() {
        val uni = Category(7, "Uni", null)
        val tasks = listOf(
            task(1, priority = Priority.HIGH, category = uni, tags = listOf("exam")),
            task(2, priority = Priority.HIGH),
            task(3, priority = Priority.LOW, category = uni),
        )
        assertEquals(listOf(1L, 2L), tasks.applyFilter(TaskFilter(priorities = setOf(Priority.HIGH)), today).map { it.id })
        assertEquals(listOf(1L, 3L), tasks.applyFilter(TaskFilter(categoryId = 7), today).map { it.id })
        assertEquals(listOf(1L), tasks.applyFilter(TaskFilter(tag = "EXAM"), today).map { it.id })
    }

    @Test
    fun dailySummaryCountsProgress() {
        val completedTodayAt = today.atTime(10, 0).atZone(zone).toInstant()
        val completedYesterdayAt = today.minusDays(1).atTime(10, 0).atZone(zone).toInstant()
        val tasks = listOf(
            task(1, due = today.minusDays(1)),                 // overdue
            task(2, due = today),                              // due today
            task(3, due = today.plusDays(2)),                  // upcoming
            task(4, due = today.plusDays(9)),                  // beyond the 7-day window
            task(5, status = TaskStatus.COMPLETED, completedAt = completedTodayAt),
            task(6, status = TaskStatus.COMPLETED, completedAt = completedYesterdayAt),
            task(7),                                           // open, no date
        )
        val s = DailySummary.from(tasks, today, noon, zone)
        assertEquals(1, s.completedToday)
        assertEquals(listOf(1L, 2L), s.dueToday.map { it.id })
        assertEquals(listOf(3L), s.upcoming.map { it.id })
        assertEquals(5, s.openCount)
        assertEquals(1, s.overdueCount)
        assertEquals(3, s.plannedToday)
        assertEquals(1f / 3f, s.progress, 0.0001f)
    }

    @Test
    fun emptyDayHasZeroProgress() {
        assertEquals(0f, DailySummary.from(emptyList(), today, noon, zone).progress)
    }
}
