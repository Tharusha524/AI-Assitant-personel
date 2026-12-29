package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.lifepilot.core.database.entity.ConversationEntity
import com.lifepilot.core.database.entity.ConversationWithCount
import com.lifepilot.core.database.entity.MemoryEntity
import com.lifepilot.core.database.entity.MessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Insert
    suspend fun insert(memory: MemoryEntity): Long

    @Query("UPDATE memories SET text = :text, updated_at = :now WHERE id = :id")
    suspend fun update(id: Long, text: String, now: Long)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM memories")
    suspend fun deleteAll()
}

@Dao
interface ConversationDao {
    @Query(
        "SELECT c.id, c.title, c.created_at, c.updated_at, " +
            "(SELECT COUNT(*) FROM messages m WHERE m.conversation_id = c.id) AS message_count, " +
            "EXISTS (SELECT 1 FROM messages v WHERE v.conversation_id = c.id AND v.by_voice = 1) AS by_voice " +
            "FROM conversations c ORDER BY c.updated_at DESC",
    )
    fun observeAll(): Flow<List<ConversationWithCount>>

    @Query("SELECT * FROM messages WHERE conversation_id = :conversationId ORDER BY created_at, id")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Insert
    suspend fun insert(conversation: ConversationEntity): Long

    @Insert
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("UPDATE conversations SET updated_at = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long)

    /** Adds a message and moves its conversation to the top, together. */
    @Transaction
    suspend fun addMessage(message: MessageEntity): Long {
        val id = insertMessage(message)
        touch(message.conversationId, message.createdAt)
        return id
    }

    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM conversations")
    suspend fun deleteAll()

    @Query(
        "SELECT c.id, c.title, c.created_at, c.updated_at, " +
            "(SELECT COUNT(*) FROM messages m WHERE m.conversation_id = c.id) AS message_count, " +
            "EXISTS (SELECT 1 FROM messages v WHERE v.conversation_id = c.id AND v.by_voice = 1) AS by_voice " +
            "FROM conversations c WHERE c.title LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR EXISTS (SELECT 1 FROM messages m WHERE m.conversation_id = c.id AND m.text LIKE '%' || :query || '%' ESCAPE '\\') " +
            "ORDER BY c.updated_at DESC LIMIT 100",
    )
    suspend fun search(query: String): List<ConversationWithCount>
}
