package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lifepilot.core.database.entity.CategoryEntity
import com.lifepilot.core.database.entity.SubtaskEntity
import com.lifepilot.core.database.entity.TagEntity
import com.lifepilot.core.database.entity.TaskEntity
import com.lifepilot.core.database.entity.TaskTagCrossRef
import com.lifepilot.core.database.entity.TaskWithDetails
import kotlinx.coroutines.flow.Flow

/**
 * The multi-step operations at the bottom run as single transactions: a task is never saved
 * without its subtasks and tags, and a completed repeating task never loses its next occurrence.
 */
@Dao
abstract class TaskDao {

    // ---- Reads ----

    @Transaction
    @Query("SELECT * FROM tasks")
    abstract fun observeAllWithDetails(): Flow<List<TaskWithDetails>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract fun observeWithDetails(id: Long): Flow<TaskWithDetails?>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract suspend fun getWithDetails(id: Long): TaskWithDetails?

    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract suspend fun getById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id = :id")
    abstract fun observeById(id: Long): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks ORDER BY created_at DESC")
    abstract fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT COUNT(*) FROM tasks WHERE status NOT IN ('COMPLETED', 'CANCELLED')")
    abstract fun observeOpenCount(): Flow<Int>

    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE")
    abstract fun observeTags(): Flow<List<TagEntity>>

    // ---- Single-table writes ----

    @Insert
    abstract suspend fun insert(task: TaskEntity): Long

    @Update
    abstract suspend fun update(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    /** Also drops any snooze: a snooze belongs to the reminder before the status changed. */
    @Query("UPDATE tasks SET status = :status, completed_at = :completedAt, updated_at = :updatedAt, snoozed_until = NULL WHERE id = :id")
    abstract suspend fun setStatus(id: Long, status: String, completedAt: Long?, updatedAt: Long)

    @Query("UPDATE tasks SET snoozed_until = :until WHERE id = :id")
    abstract suspend fun setSnoozedUntil(id: Long, until: Long?)

    @Query("UPDATE tasks SET last_reminder_at = :at WHERE id = :id")
    abstract suspend fun setLastReminderAt(id: Long, at: Long)

    @Insert
    abstract suspend fun insertSubtasks(subtasks: List<SubtaskEntity>)

    @Query("DELETE FROM subtasks WHERE task_id = :taskId")
    abstract suspend fun deleteSubtasks(taskId: Long)

    @Query("UPDATE subtasks SET is_done = :done WHERE id = :id")
    abstract suspend fun setSubtaskDone(id: Long, done: Boolean)

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    abstract suspend fun findTag(name: String): TagEntity?

    @Insert
    abstract suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTaskTags(refs: List<TaskTagCrossRef>)

    @Query("DELETE FROM task_tags WHERE task_id = :taskId")
    abstract suspend fun clearTaskTags(taskId: Long)

    @Query("DELETE FROM tags WHERE id NOT IN (SELECT tag_id FROM task_tags)")
    abstract suspend fun deleteUnusedTags()

    // ---- Transactions ----

    @Transaction
    open suspend fun insertWithDetails(task: TaskEntity, subtasks: List<SubtaskEntity>, tagNames: List<String>): Long {
        val id = insert(task.copy(id = 0))
        writeChildren(id, subtasks, tagNames)
        return id
    }

    @Transaction
    open suspend fun updateWithDetails(task: TaskEntity, subtasks: List<SubtaskEntity>, tagNames: List<String>) {
        update(task)
        deleteSubtasks(task.id)
        clearTaskTags(task.id)
        writeChildren(task.id, subtasks, tagNames)
        deleteUnusedTags()
    }

    @Transaction
    open suspend fun deleteWithCleanup(id: Long) {
        deleteById(id) // subtasks and tag links go with it (CASCADE)
        deleteUnusedTags()
    }

    /** Completes one task and, for a repeating task, inserts its next occurrence. */
    @Transaction
    open suspend fun completeAndInsertNext(
        completed: TaskEntity,
        next: TaskEntity?,
        nextSubtasks: List<SubtaskEntity>,
        nextTags: List<String>,
    ): Long? {
        update(completed)
        return next?.let { insertWithDetails(it, nextSubtasks, nextTags) }
    }

    @Transaction
    open suspend fun undoCompletion(taskId: Long, nextOccurrenceId: Long?, updatedAt: Long) {
        setStatus(taskId, status = "NOT_STARTED", completedAt = null, updatedAt = updatedAt)
        if (nextOccurrenceId != null) deleteWithCleanup(nextOccurrenceId)
    }

    /** Updates several tasks at once; all or none are saved. */
    @Transaction
    open suspend fun updateAll(tasks: List<TaskEntity>) {
        tasks.forEach { update(it) }
    }

    open suspend fun writeChildren(taskId: Long, subtasks: List<SubtaskEntity>, tagNames: List<String>) {
        insertSubtasks(subtasks.mapIndexed { index, s -> s.copy(id = 0, taskId = taskId, position = index) })
        val tagIds = tagNames.map { name -> findTag(name)?.id ?: insertTag(TagEntity(name = name)) }
        insertTaskTags(tagIds.map { TaskTagCrossRef(taskId = taskId, tagId = it) })
    }
}

@Dao
interface CategoryDao {
    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM categories WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): CategoryEntity?

    @Query("SELECT * FROM categories ORDER BY sort_order, name COLLATE NOCASE")
    fun observeAll(): Flow<List<CategoryEntity>>
}
