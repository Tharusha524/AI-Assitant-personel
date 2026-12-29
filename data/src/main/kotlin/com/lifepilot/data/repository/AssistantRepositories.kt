package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.ConversationDao
import com.lifepilot.core.database.dao.MemoryDao
import com.lifepilot.core.database.entity.ConversationEntity
import com.lifepilot.core.database.entity.ConversationWithCount
import com.lifepilot.core.database.entity.MemoryEntity
import com.lifepilot.core.database.entity.MessageEntity
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.Conversation
import com.lifepilot.domain.ai.ConversationRepository
import com.lifepilot.domain.ai.Memory
import com.lifepilot.domain.ai.MemoryRepository
import com.lifepilot.domain.ai.StoredMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

internal class DefaultMemoryRepository @Inject constructor(
    private val dao: MemoryDao,
    private val time: TimeSource,
) : MemoryRepository {

    override fun observeMemories(): Flow<List<Memory>> =
        dao.observeAll().map { rows -> rows.map { Memory(it.id, it.text, Instant.ofEpochMilli(it.createdAt), Instant.ofEpochMilli(it.updatedAt)) } }
            .distinctUntilChanged()

    override suspend fun add(text: String): Long {
        val now = time.now().toEpochMilli()
        return dao.insert(MemoryEntity(text = clean(text), createdAt = now, updatedAt = now))
    }

    override suspend fun update(id: Long, text: String) = dao.update(id, clean(text), time.now().toEpochMilli())

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun deleteAll() = dao.deleteAll()

    private fun clean(text: String): String {
        val t = text.trim().take(MemoryRepository.MAX_LENGTH)
        require(t.isNotEmpty()) { "A memory cannot be empty" }
        return t
    }
}

internal class DefaultConversationRepository @Inject constructor(
    private val dao: ConversationDao,
    private val time: TimeSource,
) : ConversationRepository {

    override fun observeConversations(): Flow<List<Conversation>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeMessages(conversationId: Long): Flow<List<StoredMessage>> =
        dao.observeMessages(conversationId).map { rows ->
            rows.map {
                StoredMessage(
                    id = it.id,
                    conversationId = it.conversationId,
                    role = if (it.role == ChatRole.USER.wire) ChatRole.USER else ChatRole.ASSISTANT,
                    text = it.text,
                    createdAt = Instant.ofEpochMilli(it.createdAt),
                    actionLabel = it.actionLabel,
                    byVoice = it.byVoice,
                )
            }
        }.distinctUntilChanged()

    override suspend fun create(firstMessage: String): Long {
        val now = time.now().toEpochMilli()
        return dao.insert(ConversationEntity(title = titleFrom(firstMessage), createdAt = now, updatedAt = now))
    }

    override suspend fun addMessage(conversationId: Long, role: ChatRole, text: String, actionLabel: String?, byVoice: Boolean): Long {
        require(role != ChatRole.SYSTEM) { "System prompts are not stored" }
        return dao.addMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role.wire,
                text = text.take(MAX_MESSAGE),
                createdAt = time.now().toEpochMilli(),
                actionLabel = actionLabel,
                byVoice = byVoice,
            ),
        )
    }

    override suspend fun rename(id: Long, title: String) {
        val t = title.trim().take(MAX_TITLE)
        if (t.isNotEmpty()) dao.rename(id, t)
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun deleteAll() = dao.deleteAll()

    override suspend fun search(query: String): List<Conversation> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        // LIKE wildcards in the user's text are matched literally.
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.search(escaped).map { it.toDomain() }
    }

    private fun ConversationWithCount.toDomain() =
        Conversation(id, title, Instant.ofEpochMilli(createdAt), Instant.ofEpochMilli(updatedAt), messageCount, byVoice)

    companion object {
        private const val MAX_TITLE = 60
        private const val MAX_MESSAGE = 20_000

        /** The first line of the first message, shortened at a word. */
        fun titleFrom(message: String): String {
            val line = message.trim().lineSequence().firstOrNull().orEmpty().trim()
            if (line.length <= MAX_TITLE) return line.ifEmpty { "Chat" }
            val cut = line.take(MAX_TITLE)
            val space = cut.lastIndexOf(' ')
            return (if (space > MAX_TITLE / 2) cut.take(space) else cut).trimEnd() + "…"
        }
    }
}
