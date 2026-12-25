package com.lifepilot.domain.repository

import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.Tag
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import kotlinx.coroutines.flow.Flow

/**
 * Every write is one database transaction. Drafts are normalized and validated here as a
 * last guard; an invalid draft throws [com.lifepilot.domain.model.InvalidTaskException].
 */
interface TaskRepository {
    fun observeTasks(): Flow<List<Task>>
    fun observeTask(id: Long): Flow<Task?>
    fun observeCategories(): Flow<List<Category>>
    fun observeTags(): Flow<List<Tag>>

    suspend fun create(draft: TaskDraft): Long
    suspend fun update(id: Long, draft: TaskDraft)
    suspend fun delete(id: Long)
    suspend fun duplicate(id: Long): Long?
    suspend fun setStatus(id: Long, status: TaskStatus)

    /**
     * Marks a task completed. For a repeating task this also creates the next occurrence,
     * in the same transaction, and returns its id.
     */
    suspend fun complete(id: Long): CompletionResult?

    /** Reverses [complete], including removing the occurrence it created. */
    suspend fun undoComplete(result: CompletionResult)

    suspend fun reopen(id: Long)
    suspend fun setSubtaskDone(subtaskId: Long, done: Boolean)

    suspend fun createCategory(name: String, colorArgb: Int?): Long
    suspend fun deleteCategory(id: Long)
}

data class CompletionResult(val taskId: Long, val nextOccurrenceId: Long?)
