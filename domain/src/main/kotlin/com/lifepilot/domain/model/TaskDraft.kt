package com.lifepilot.domain.model

import java.time.LocalDate
import java.time.LocalTime

data class SubtaskDraft(val title: String, val isDone: Boolean = false)

/**
 * What a user (or, later, the AI assistant) wants a task to look like. Repositories only
 * accept a draft that passes [validate], so the same rules apply to every way of saving.
 */
data class TaskDraft(
    val title: String,
    val description: String = "",
    val categoryId: Long? = null,
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val estimatedMinutes: Int? = null,
    val reminderMinutesBefore: Int? = null,
    val recurrence: Recurrence? = null,
    val subtasks: List<SubtaskDraft> = emptyList(),
    val tags: List<String> = emptyList(),
    /** The goal this task moves forward, if any. */
    val goalId: Long? = null,
    val projectId: Long? = null,
) {
    /** Trims text, drops empty subtasks and duplicate tags (ignoring case). */
    fun normalized(): TaskDraft = copy(
        title = title.trim(),
        description = description.trim(),
        subtasks = subtasks.map { it.copy(title = it.title.trim()) }.filter { it.title.isNotEmpty() },
        tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
    )

    /** Checks a [normalized] draft. An empty list means it can be saved. */
    fun validate(): List<TaskDraftError> = buildList {
        if (title.isBlank()) add(TaskDraftError.TITLE_BLANK)
        if (title.length > MAX_TITLE) add(TaskDraftError.TITLE_TOO_LONG)
        if (description.length > MAX_DESCRIPTION) add(TaskDraftError.DESCRIPTION_TOO_LONG)
        if (dueTime != null && dueDate == null) add(TaskDraftError.TIME_WITHOUT_DATE)
        if (estimatedMinutes != null && estimatedMinutes !in 1..MAX_ESTIMATE_MINUTES) {
            add(TaskDraftError.ESTIMATE_OUT_OF_RANGE)
        }
        if (reminderMinutesBefore != null) {
            if (dueDate == null) add(TaskDraftError.REMINDER_WITHOUT_DATE)
            if (reminderMinutesBefore !in 0..MAX_REMINDER_MINUTES) add(TaskDraftError.REMINDER_OUT_OF_RANGE)
        }
        if (recurrence != null) {
            if (dueDate == null) add(TaskDraftError.RECURRENCE_WITHOUT_DATE)
            if (!recurrence.isValid) add(TaskDraftError.RECURRENCE_INVALID)
        }
        if (subtasks.size > MAX_SUBTASKS) add(TaskDraftError.TOO_MANY_SUBTASKS)
        if (subtasks.any { it.title.length > MAX_TITLE }) add(TaskDraftError.SUBTASK_TOO_LONG)
        if (tags.size > MAX_TAGS) add(TaskDraftError.TOO_MANY_TAGS)
        if (tags.any { it.length > MAX_TAG }) add(TaskDraftError.TAG_TOO_LONG)
    }

    companion object {
        const val MAX_TITLE = 200
        const val MAX_DESCRIPTION = 5_000
        const val MAX_ESTIMATE_MINUTES = 24 * 60
        const val MAX_REMINDER_MINUTES = 7 * 24 * 60
        const val MAX_SUBTASKS = 100
        const val MAX_TAGS = 20
        const val MAX_TAG = 40
    }
}

enum class TaskDraftError {
    TITLE_BLANK,
    TITLE_TOO_LONG,
    DESCRIPTION_TOO_LONG,
    TIME_WITHOUT_DATE,
    ESTIMATE_OUT_OF_RANGE,
    REMINDER_WITHOUT_DATE,
    REMINDER_OUT_OF_RANGE,
    RECURRENCE_WITHOUT_DATE,
    RECURRENCE_INVALID,
    TOO_MANY_SUBTASKS,
    SUBTASK_TOO_LONG,
    TOO_MANY_TAGS,
    TAG_TOO_LONG,
}

class InvalidTaskException(val errors: List<TaskDraftError>) :
    IllegalArgumentException("Invalid task: $errors")
