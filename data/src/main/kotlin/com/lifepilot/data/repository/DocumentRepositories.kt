package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.DocumentDao
import com.lifepilot.core.database.entity.DocumentChunkEntity
import com.lifepilot.core.database.entity.DocumentEntity
import com.lifepilot.core.database.entity.DocumentWithCount
import com.lifepilot.domain.knowledge.Document
import com.lifepilot.domain.knowledge.DocumentChunk
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.DocumentLimits
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.DocumentReadException
import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.domain.knowledge.ExtractedDocument
import com.lifepilot.domain.knowledge.TextChunker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

internal class DefaultDocumentRepository @Inject constructor(
    private val dao: DocumentDao,
    private val time: TimeSource,
) : DocumentRepository {

    override fun observeDocuments(): Flow<List<Document>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeDocument(id: Long): Flow<Document?> = dao.observe(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun chunks(documentId: Long): List<DocumentChunk> = dao.chunks(documentId).map { it.toDomain() }

    override suspend fun allChunks(): List<DocumentChunk> = dao.allChunks().map { it.toDomain() }

    override suspend fun add(document: ExtractedDocument): Long {
        if (document.charCount > DocumentLimits.MAX_CHARS) throw DocumentReadException(DocumentReadError.TOO_LARGE)
        val chunks = TextChunker.split(document.pages, document.isPaged)
        if (chunks.isEmpty()) throw DocumentReadException(DocumentReadError.NO_TEXT)
        val entity = DocumentEntity(
            title = cleanTitle(document.title),
            kind = document.kind.name,
            sizeBytes = document.sizeBytes,
            pageCount = if (document.isPaged) document.pages.size else null,
            charCount = document.charCount,
            addedAt = time.now().toEpochMilli(),
        )
        return dao.insertWithChunks(entity, chunks.mapIndexed { i, c -> DocumentChunkEntity(documentId = 0, position = i, text = c.text, page = c.page) })
    }

    override suspend fun rename(id: Long, title: String) {
        val clean = cleanTitle(title)
        require(clean.isNotEmpty()) { "Title is blank" }
        dao.rename(id, clean)
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    private fun cleanTitle(title: String) = title.trim().replace(Regex("\\s+"), " ").take(DocumentLimits.MAX_TITLE).ifEmpty { "Document" }

    private fun DocumentWithCount.toDomain() = Document(
        id = id,
        title = title,
        kind = DocumentKind.entries.firstOrNull { it.name == kind } ?: DocumentKind.TEXT,
        sizeBytes = sizeBytes,
        pageCount = pageCount,
        charCount = charCount,
        chunkCount = chunkCount,
        addedAt = Instant.ofEpochMilli(addedAt),
    )

    private fun DocumentChunkEntity.toDomain() = DocumentChunk(id, documentId, position, text, page)
}
