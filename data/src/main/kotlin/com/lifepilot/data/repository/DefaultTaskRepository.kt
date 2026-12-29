package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.CategoryDao
import com.lifepilot.core.database.dao.TaskDao
import com.lifepilot.core.database.entity.CategoryEntity
import com.lifepilot.core.database.entity.SubtaskEntity
import com.lifepilot.core.database.entity.TaskEntity
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.InvalidTaskException
import com.lifepilot.domain.model.SubtaskDraft
import com.lifepilot.domain.model.Tag
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import com.lifepilot.domain.repository.CompletionResult
import com.lifepilot.domain.repository.DueChange
import com.lifepilot.domain.repository.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

internal class DefaultTaskRepository @Inject constructor(
    private val taskDao: TaskDao,
    private val categoryDao: CategoryDao,
    private val time: TimeSource,
) : TaskRepository {

    override fun observeTasks(): Flow<List<Task>> =
        taskDao.observeAllWithDetails().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()
            // Long lists take a moment; not on the screen's thread.
            .flowOn(Dispatchers.Default)

    override fun observeTask(id: Long): Flow<Task?> =
        taskDao.observeWithDetails(id).map { it?.toDomain() }.distinctUntilChanged()

    override fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeTags(): Flow<List<Tag>> =
        taskDao.observeTags().map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(draft: TaskDraft): Long {
        val clean = draft.checked()
        return taskDao.insertWithDetails(clean.toEntity(null, nowMillis()), clean.subtasks.toEntities(), clean.tags)
    }

    override suspend fun update(id: Long, draft: TaskDraft) {
        val clean = draft.checked()
        val existing = taskDao.getById(id) ?: throw NoSuchElementException("Task $id not found")
        val wasDone = existing.status == TaskStatus.COMPLETED.name
        val nowDone = clean.status == TaskStatus.COMPLETED
        when {
            // Marked done in the editor: save the edits first, then complete it properly so a
            // repeating task still gets its next occurrence.
            !wasDone && nowDone -> {
                val keepStatus = clean.copy(status = enumOr(existing.status, TaskStatus.NOT_STARTED))
                taskDao.updateWithDetails(keepStatus.toEntity(existing, nowMillis()), clean.subtasks.toEntities(), clean.tags)
                complete(id)
            }
            wasDone && !nowDone -> {
                val entity = clean.toEntity(existing, nowMillis()).withoutSpentRecurrence(existing)
                taskDao.updateWithDetails(entity, clean.subtasks.toEntities(), clean.tags)
            }
            else -> taskDao.updateWithDetails(clean.toEntity(existing, nowMillis()), clean.subtasks.toEntities(), clean.tags)
        }
    }

    override suspend fun delete(id: Long) = taskDao.deleteWithCleanup(id)

    override suspend fun duplicate(id: Long): Long? {
        val original = taskDao.getWithDetails(id)?.toDomain() ?: return null
        val draft = original.toDraft().copy(
            status = TaskStatus.NOT_STARTED,
            subtasks = original.subtasks.map { SubtaskDraft(it.title, isDone = false) },
        )
        return create(draft)
    }

    override suspend fun setStatus(id: Long, status: TaskStatus) {
        if (status == TaskStatus.COMPLETED) {
            complete(id)
            return
        }
        val existing = taskDao.getById(id) ?: return
        if (existing.status == TaskStatus.COMPLETED.name) {
            taskDao.update(
                existing.copy(status = status.name, completedAt = null, updatedAt = nowMillis())
                    .withoutSpentRecurrence(existing),
            )
        } else {
            taskDao.setStatus(id, status.name, completedAt = null, updatedAt = nowMillis())
        }
    }

    override suspend fun complete(id: Long): CompletionResult? {
        val row = taskDao.getWithDetails(id) ?: return null
        val task = row.task
        if (task.status == TaskStatus.COMPLETED.name) return null

        val now = nowMillis()
        val completed = task.copy(status = TaskStatus.COMPLETED.name, completedAt = now, updatedAt = now, snoozedUntil = null)

        val recurrence = task.toRecurrence()
        val dueDay = task.dueDate
        val next = if (recurrence != null && dueDay != null) {
            val nextDate = recurrence.nextOccurrence(LocalDate.ofEpochDay(dueDay), time.today())
            task.copy(
                id = 0,
                status = TaskStatus.NOT_STARTED.name,
                completedAt = null,
                createdAt = now,
                updatedAt = now,
                dueDate = nextDate.toEpochDay(),
                postponedCount = 0,
                snoozedUntil = null,
                lastReminderAt = null,
            )
        } else {
            null
        }
        val nextSubtasks = row.subtasks.sortedBy { it.position }.map { SubtaskEntity(title = it.title) }
        val nextId = taskDao.completeAndInsertNext(completed, next, nextSubtasks, row.tags.map { it.name })
        return CompletionResult(taskId = id, nextOccurrenceId = nextId)
    }

    override suspend fun undoComplete(result: CompletionResult) {
        taskDao.undoCompletion(result.taskId, result.nextOccurrenceId, nowMillis())
    }

    override suspend fun reopen(id: Long) = setStatus(id, TaskStatus.NOT_STARTED)

    /**
     * Completing a repeating task that has a due date already created its next occurrence, so the
     * series lives on in that copy. When the completed one is reopened it becomes a one-off;
     * keeping its repeat rule would run the series twice.
     */
    private fun TaskEntity.withoutSpentRecurrence(before: TaskEntity): TaskEntity =
        if (before.recurrenceFrequency != null && before.dueDate != null) {
            copy(recurrenceFrequency = null, recurrenceInterval = 1, recurrenceDays = 0, recurrenceMonthDay = null)
        } else {
            this
        }

    override suspend fun setSubtaskDone(subtaskId: Long, done: Boolean) = taskDao.setSubtaskDone(subtaskId, done)

    override suspend fun createCategory(name: String, colorArgb: Int?): Long {
        val clean = name.trim()
        require(clean.isNotEmpty() && clean.length <= MAX_CATEGORY_NAME) { "Invalid category name" }
        // Re-use an existing category with the same name instead of failing.
        categoryDao.findByName(clean)?.let { return it.id }
        return categoryDao.insert(CategoryEntity(name = clean, colorArgb = colorArgb, createdAt = nowMillis()))
    }

    override suspend fun deleteCategory(id: Long) = categoryDao.deleteById(id)

    override suspend fun snooze(id: Long, until: Instant) = taskDao.setSnoozedUntil(id, until.toEpochMilli())

    override suspend fun markReminderShown(id: Long, at: Instant) = taskDao.setLastReminderAt(id, at.toEpochMilli())

    override suspend fun applyDueChanges(changes: List<DueChange>): List<DueChange> {
        val now = nowMillis()
        val previous = mutableListOf<DueChange>()
        val rows = changes.mapNotNull { change ->
            val existing = taskDao.getById(change.taskId) ?: return@mapNotNull null
            previous += DueChange(
                taskId = existing.id,
                date = existing.dueDate?.let(LocalDate::ofEpochDay),
                time = existing.dueMinute?.takeIf { it in 0 until 24 * 60 }?.let(::minuteOfDayToLocalTime),
                reminderMinutesBefore = existing.reminderMinutes,
                postponedCount = existing.postponedCount,
            )
            val newDay = change.date?.toEpochDay()
            val oldDay = existing.dueDate
            val postponed = change.postponedCount
                ?: if (oldDay != null && newDay != null && newDay > oldDay) existing.postponedCount + 1 else existing.postponedCount
            existing.copy(
                dueDate = newDay,
                dueMinute = if (newDay == null) null else change.time?.toMinuteOfDay(),
                // A reminder needs a date, and a repeat rule too (same rules as TaskDraft.validate).
                reminderMinutes = if (newDay == null) null else change.reminderMinutesBefore,
                recurrenceFrequency = if (newDay == null) null else existing.recurrenceFrequency,
                postponedCount = postponed,
                snoozedUntil = null,
                updatedAt = now,
            )
        }
        taskDao.updateAll(rows)
        return previous
    }

    private fun TaskDraft.checked(): TaskDraft {
        val clean = normalized()
        val errors = clean.validate()
        if (errors.isNotEmpty()) throw InvalidTaskException(errors)
        return clean
    }

    private fun nowMillis(): Long = time.now().toEpochMilli()

    companion object {
        const val MAX_CATEGORY_NAME = 40
    }
}
