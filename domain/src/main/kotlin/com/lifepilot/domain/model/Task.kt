package com.lifepilot.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Declared from most to least important. */
enum class Priority { URGENT, HIGH, MEDIUM, LOW }

enum class TaskStatus {
    NOT_STARTED, IN_PROGRESS, COMPLETED, CANCELLED;

    val isOpen: Boolean get() = this == NOT_STARTED || this == IN_PROGRESS
}

data class Category(val id: Long, val name: String, val colorArgb: Int?)

data class Tag(val id: Long, val name: String)

data class Subtask(val id: Long, val title: String, val isDone: Boolean)

data class Task(
    val id: Long,
    val title: String,
    val description: String,
    val category: Category?,
    val priority: Priority,
    val status: TaskStatus,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** A calendar date in the user's own time zone; it does not move if the zone changes. */
    val dueDate: LocalDate?,
    val dueTime: LocalTime?,
    val estimatedMinutes: Int?,
    val completedAt: Instant?,
    val reminderMinutesBefore: Int?,
    val recurrence: Recurrence?,
    /** How many times the due date was moved later. Used for analytics and advice. */
    val postponedCount: Int,
    val subtasks: List<Subtask>,
    val tags: List<Tag>,
    /** Set when the user snoozed the reminder; it then fires at this time instead. */
    val snoozedUntil: Instant? = null,
    /** The reminder time that was last shown, so the same reminder is never shown twice. */
    val lastReminderAt: Instant? = null,
    val goalId: Long? = null,
    val projectId: Long? = null,
) {
    val isOpen: Boolean get() = status.isOpen

    fun isOverdue(today: LocalDate, now: LocalTime): Boolean {
        val due = dueDate ?: return false
        if (!isOpen) return false
        if (due < today) return true
        return due == today && dueTime != null && dueTime < now
    }

    fun toDraft(): TaskDraft = TaskDraft(
        title = title,
        description = description,
        categoryId = category?.id,
        priority = priority,
        status = status,
        dueDate = dueDate,
        dueTime = dueTime,
        estimatedMinutes = estimatedMinutes,
        reminderMinutesBefore = reminderMinutesBefore,
        recurrence = recurrence,
        subtasks = subtasks.map { SubtaskDraft(it.title, it.isDone) },
        tags = tags.map { it.name },
        goalId = goalId,
        projectId = projectId,
    )
}
