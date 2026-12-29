package com.lifepilot.domain.ai

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Something the assistant remembers about the user. The user can see, edit and delete every one. */
data class Memory(
    val id: Long,
    val text: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)

interface MemoryRepository {
    fun observeMemories(): Flow<List<Memory>>
    suspend fun add(text: String): Long
    suspend fun update(id: Long, text: String)
    suspend fun delete(id: Long)
    suspend fun deleteAll()

    companion object {
        const val MAX_LENGTH = 500
    }
}

data class Conversation(
    val id: Long,
    val title: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val messageCount: Int,
    /** At least one message in it was spoken. */
    val byVoice: Boolean = false,
)

data class StoredMessage(
    val id: Long,
    val conversationId: Long,
    val role: ChatRole,
    val text: String,
    val createdAt: Instant,
    /** For assistant messages that ran an action: a short label such as "Task added". */
    val actionLabel: String? = null,
    /** The user said this instead of typing it. */
    val byVoice: Boolean = false,
)

interface ConversationRepository {
    fun observeConversations(): Flow<List<Conversation>>
    fun observeMessages(conversationId: Long): Flow<List<StoredMessage>>

    /** Creates a conversation titled from its first message. */
    suspend fun create(firstMessage: String): Long
    suspend fun addMessage(conversationId: Long, role: ChatRole, text: String, actionLabel: String? = null, byVoice: Boolean = false): Long
    suspend fun rename(id: Long, title: String)
    suspend fun delete(id: Long)
    suspend fun deleteAll()

    /** Conversations with a message containing [query], newest first. */
    suspend fun search(query: String): List<Conversation>
}
