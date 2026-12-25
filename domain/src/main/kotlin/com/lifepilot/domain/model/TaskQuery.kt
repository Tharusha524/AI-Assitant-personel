package com.lifepilot.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class TaskView { OPEN, TODAY, UPCOMING, COMPLETED, ALL }

enum class TaskSort { DUE_DATE, PRIORITY, CREATED, TITLE }

data class TaskFilter(
    val view: TaskView = TaskView.OPEN,
    val query: String = "",
    val priorities: Set<Priority> = emptySet(),
    val categoryId: Long? = null,
    val tag: String? = null,
    val sort: TaskSort = TaskSort.DUE_DATE,
) {
    val hasExtraFilters: Boolean get() = priorities.isNotEmpty() || categoryId != null || tag != null
}

/** Applies the user's view, search, filters and sort order. Pure, so it is unit-tested. */
fun List<Task>.applyFilter(filter: TaskFilter, today: LocalDate): List<Task> {
    val query = filter.query.trim().lowercase()
    return asSequence()
        .filter { task ->
            when (filter.view) {
                TaskView.OPEN -> task.isOpen
                TaskView.TODAY -> task.isOpen && task.dueDate != null && task.dueDate <= today
                TaskView.UPCOMING -> task.isOpen && task.dueDate != null && task.dueDate > today
                TaskView.COMPLETED -> task.status == TaskStatus.COMPLETED
                TaskView.ALL -> true
            }
        }
        .filter { filter.priorities.isEmpty() || it.priority in filter.priorities }
        .filter { filter.categoryId == null || it.category?.id == filter.categoryId }
        .filter { task -> filter.tag == null || task.tags.any { it.name.equals(filter.tag, ignoreCase = true) } }
        .filter { query.isEmpty() || it.matches(query) }
        .sortedWith(comparatorFor(filter.sort, filter.view))
        .toList()
}

private fun Task.matches(query: String): Boolean =
    title.lowercase().contains(query) ||
        description.lowercase().contains(query) ||
        category?.name?.lowercase()?.contains(query) == true ||
        tags.any { it.name.lowercase().contains(query) } ||
        subtasks.any { it.title.lowercase().contains(query) }

/** Earliest due first; timed tasks before "any time" tasks on the same day; undated last. */
val byDueDate: Comparator<Task> =
    compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }
        .thenBy(nullsLast()) { it.dueTime }
        .thenBy { it.priority.ordinal }
        .thenBy { it.createdAt }

private fun comparatorFor(sort: TaskSort, view: TaskView): Comparator<Task> = when (sort) {
    TaskSort.DUE_DATE ->
        if (view == TaskView.COMPLETED) compareByDescending(nullsLast<Instant>()) { it.completedAt } else byDueDate
    TaskSort.PRIORITY -> compareBy<Task> { it.priority.ordinal }.then(byDueDate)
    TaskSort.CREATED -> compareByDescending<Task> { it.createdAt }
    TaskSort.TITLE -> compareBy<Task, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.then(byDueDate)
}

/** What the Home screen shows about today. */
data class DailySummary(
    val completedToday: Int,
    /** Open tasks due today or overdue, most urgent first. */
    val dueToday: List<Task>,
    /** Open tasks due in the next [UPCOMING_DAYS] days, not counting today. */
    val upcoming: List<Task>,
    val openCount: Int,
    val overdueCount: Int,
) {
    val plannedToday: Int get() = completedToday + dueToday.size
    val progress: Float get() = if (plannedToday == 0) 0f else completedToday.toFloat() / plannedToday

    companion object {
        const val UPCOMING_DAYS = 7L

        fun from(tasks: List<Task>, today: LocalDate, now: LocalTime, zone: ZoneId): DailySummary {
            val open = tasks.filter { it.isOpen }
            val lastUpcomingDay = today.plusDays(UPCOMING_DAYS)
            return DailySummary(
                completedToday = tasks.count { task ->
                    task.status == TaskStatus.COMPLETED &&
                        task.completedAt?.atZone(zone)?.toLocalDate() == today
                },
                dueToday = open.filter { it.dueDate != null && it.dueDate <= today }.sortedWith(byDueDate),
                upcoming = open
                    .filter { it.dueDate != null && it.dueDate > today && it.dueDate <= lastUpcomingDay }
                    .sortedWith(byDueDate),
                openCount = open.size,
                overdueCount = open.count { it.isOverdue(today, now) },
            )
        }
    }
}
