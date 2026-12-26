package com.lifepilot.feature.tasks.editor

import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Recurrence
import com.lifepilot.domain.model.RecurrenceFrequency
import com.lifepilot.domain.model.SubtaskDraft
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * The editor's working copy. It is plain serializable data so it can be written to the saved
 * state on every change: typing survives rotation and Android killing the app in the background.
 */
@Serializable
data class EditorDraft(
    val title: String = "",
    val description: String = "",
    val categoryId: Long? = null,
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val dueEpochDay: Long? = null,
    val dueMinute: Int? = null,
    val estimatedMinutes: Int? = null,
    /** Minutes before the due time. Only used once the task has a date and time. */
    val reminderMinutes: Int? = null,
    val repeat: RepeatDraft? = null,
    val subtasks: List<SubtaskItem> = emptyList(),
    val tags: List<String> = emptyList(),
    val goalId: Long? = null,
    val projectId: Long? = null,
) {
    val dueDate: LocalDate? get() = dueEpochDay?.let(LocalDate::ofEpochDay)
    val dueTime: LocalTime? get() = dueMinute?.let(::minuteOfDayToLocalTime)

    fun withDueDate(date: LocalDate?): EditorDraft =
        if (date == null) {
            // The reminder choice is kept, so it comes back if a date is picked again.
            copy(dueEpochDay = null, dueMinute = null, repeat = null)
        } else {
            copy(dueEpochDay = date.toEpochDay())
        }

    fun withDueTime(time: LocalTime?): EditorDraft = copy(dueMinute = time?.toMinuteOfDay())

    fun toTaskDraft(): TaskDraft = TaskDraft(
        title = title,
        description = description,
        categoryId = categoryId,
        priority = priority,
        status = status,
        dueDate = dueDate,
        dueTime = dueTime,
        estimatedMinutes = estimatedMinutes,
        reminderMinutesBefore = reminderMinutes.takeIf { dueDate != null },
        recurrence = repeat?.toRecurrence(dueDate),
        subtasks = subtasks.map { SubtaskDraft(it.title, it.isDone) },
        tags = tags,
        goalId = goalId,
        projectId = projectId,
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(text: String): EditorDraft? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        fun from(task: Task): EditorDraft = EditorDraft(
            title = task.title,
            description = task.description,
            categoryId = task.category?.id,
            priority = task.priority,
            status = task.status,
            dueEpochDay = task.dueDate?.toEpochDay(),
            dueMinute = task.dueTime?.toMinuteOfDay(),
            estimatedMinutes = task.estimatedMinutes,
            reminderMinutes = task.reminderMinutesBefore,
            repeat = task.recurrence?.let(RepeatDraft::from),
            subtasks = task.subtasks.mapIndexed { i, s -> SubtaskItem(key = i.toLong(), title = s.title, isDone = s.isDone) },
            tags = task.tags.map { it.name },
            goalId = task.goalId,
            projectId = task.projectId,
        )
    }
}

@Serializable
data class RepeatDraft(
    val frequency: RecurrenceFrequency,
    val interval: Int = 1,
    /** ISO day numbers, 1 = Monday. */
    val days: List<Int> = emptyList(),
) {
    fun toRecurrence(due: LocalDate?): Recurrence = Recurrence(
        frequency = frequency,
        interval = interval,
        daysOfWeek = if (frequency == RecurrenceFrequency.WEEKLY) days.map(DayOfWeek::of).toSet() else emptySet(),
        // Monthly repeats keep the due date's day, so the 31st stays the 31st (or month end).
        dayOfMonth = if (frequency == RecurrenceFrequency.MONTHLY) due?.dayOfMonth else null,
    )

    companion object {
        fun from(r: Recurrence) = RepeatDraft(r.frequency, r.interval, r.daysOfWeek.map { it.value }.sorted())
    }
}

@Serializable
data class SubtaskItem(val key: Long, val title: String, val isDone: Boolean = false)
