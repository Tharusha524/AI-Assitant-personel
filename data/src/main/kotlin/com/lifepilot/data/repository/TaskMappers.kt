package com.lifepilot.data.repository

import com.lifepilot.core.database.entity.CategoryEntity
import com.lifepilot.core.database.entity.SubtaskEntity
import com.lifepilot.core.database.entity.TagEntity
import com.lifepilot.core.database.entity.TaskEntity
import com.lifepilot.core.database.entity.TaskWithDetails
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Recurrence
import com.lifepilot.domain.model.RecurrenceFrequency
import com.lifepilot.domain.model.Subtask
import com.lifepilot.domain.model.SubtaskDraft
import com.lifepilot.domain.model.Tag
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

internal fun TaskWithDetails.toDomain(): Task = Task(
    id = task.id,
    title = task.title,
    description = task.description,
    category = category?.toDomain(),
    priority = enumOr(task.priority, Priority.MEDIUM),
    status = enumOr(task.status, TaskStatus.NOT_STARTED),
    createdAt = Instant.ofEpochMilli(task.createdAt),
    updatedAt = Instant.ofEpochMilli(task.updatedAt),
    dueDate = task.dueDate?.let(LocalDate::ofEpochDay),
    dueTime = task.dueMinute?.takeIf { it in 0 until 24 * 60 }?.let(::minuteOfDayToLocalTime),
    estimatedMinutes = task.estimatedMinutes,
    completedAt = task.completedAt?.let(Instant::ofEpochMilli),
    reminderMinutesBefore = task.reminderMinutes,
    recurrence = task.toRecurrence(),
    postponedCount = task.postponedCount,
    subtasks = subtasks.sortedBy { it.position }.map { Subtask(it.id, it.title, it.isDone) },
    tags = tags.sortedBy { it.name.lowercase() }.map { Tag(it.id, it.name) },
    snoozedUntil = task.snoozedUntil?.let(Instant::ofEpochMilli),
    lastReminderAt = task.lastReminderAt?.let(Instant::ofEpochMilli),
    goalId = task.goalId,
    projectId = task.projectId,
)

internal fun CategoryEntity.toDomain() = Category(id = id, name = name, colorArgb = colorArgb)

internal fun TagEntity.toDomain() = Tag(id = id, name = name)

internal fun TaskEntity.toRecurrence(): Recurrence? {
    val frequency = recurrenceFrequency
        ?.let { stored -> RecurrenceFrequency.entries.firstOrNull { it.name == stored } }
        ?: return null
    return Recurrence(
        frequency = frequency,
        interval = recurrenceInterval,
        daysOfWeek = DayOfWeek.entries.filter { recurrenceDays and (1 shl (it.value - 1)) != 0 }.toSet(),
        dayOfMonth = recurrenceMonthDay,
    ).takeIf { it.isValid }
}

/** Builds the row for [draft]. [existing] keeps id, creation time and history fields. */
internal fun TaskDraft.toEntity(existing: TaskEntity?, nowMillis: Long): TaskEntity {
    val newDueDay = dueDate?.toEpochDay()
    val postponed = existing?.let {
        val oldDue = it.dueDate
        if (oldDue != null && newDueDay != null && newDueDay > oldDue) it.postponedCount + 1 else it.postponedCount
    } ?: 0
    val newDueMinute = dueTime?.toMinuteOfDay()
    // A snooze is for the reminder as it was. Moving the task, changing the reminder or
    // closing the task cancels it.
    val keepSnooze = existing != null && status.isOpen &&
        existing.dueDate == newDueDay && existing.dueMinute == newDueMinute &&
        existing.reminderMinutes == reminderMinutesBefore
    val completedAt = when {
        status != TaskStatus.COMPLETED -> null
        existing?.completedAt != null -> existing.completedAt
        else -> nowMillis
    }
    return TaskEntity(
        id = existing?.id ?: 0,
        title = title,
        description = description,
        categoryId = categoryId,
        priority = priority.name,
        status = status.name,
        createdAt = existing?.createdAt ?: nowMillis,
        updatedAt = nowMillis,
        dueDate = newDueDay,
        dueMinute = newDueMinute,
        estimatedMinutes = estimatedMinutes,
        completedAt = completedAt,
        reminderMinutes = reminderMinutesBefore,
        recurrenceFrequency = recurrence?.frequency?.name,
        recurrenceInterval = recurrence?.interval ?: 1,
        recurrenceDays = recurrence?.daysOfWeek?.fold(0) { bits, day -> bits or (1 shl (day.value - 1)) } ?: 0,
        recurrenceMonthDay = recurrence?.dayOfMonth,
        postponedCount = postponed,
        snoozedUntil = if (keepSnooze) existing?.snoozedUntil else null,
        lastReminderAt = existing?.lastReminderAt,
        goalId = goalId,
        projectId = projectId,
    )
}

internal fun List<SubtaskDraft>.toEntities(): List<SubtaskEntity> =
    map { SubtaskEntity(title = it.title, isDone = it.isDone) }

internal inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default
