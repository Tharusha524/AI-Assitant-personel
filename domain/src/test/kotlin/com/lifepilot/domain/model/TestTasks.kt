package com.lifepilot.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Builds a task for tests; only the fields a test cares about need to be given. */
internal fun testTask(
    id: Long,
    priority: Priority = Priority.MEDIUM,
    status: TaskStatus = TaskStatus.NOT_STARTED,
    due: LocalDate? = null,
    time: LocalTime? = null,
    estimate: Int? = null,
    reminder: Int? = null,
    recurrence: Recurrence? = null,
    snoozedUntil: Instant? = null,
    lastReminderAt: Instant? = null,
    created: Long = id,
) = Task(
    id = id, title = "Task $id", description = "", category = null, priority = priority, status = status,
    createdAt = Instant.ofEpochSecond(created), updatedAt = Instant.ofEpochSecond(created),
    dueDate = due, dueTime = time, estimatedMinutes = estimate, completedAt = null,
    reminderMinutesBefore = reminder, recurrence = recurrence, postponedCount = 0,
    subtasks = emptyList(), tags = emptyList(), snoozedUntil = snoozedUntil, lastReminderAt = lastReminderAt,
)
