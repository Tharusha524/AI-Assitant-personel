package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.lifepilot.core.database.entity.DocumentChunkEntity
import com.lifepilot.core.database.entity.DocumentEntity
import com.lifepilot.core.database.entity.DocumentWithCount
import kotlinx.coroutines.flow.Flow

@Dao
abstract class DocumentDao {
    @Query(
        "SELECT d.*, (SELECT COUNT(*) FROM document_chunks c WHERE c.document_id = d.id) AS chunk_count " +
            "FROM documents d ORDER BY d.added_at DESC, d.id DESC",
    )
    abstract fun observeAll(): Flow<List<DocumentWithCount>>

    @Query(
        "SELECT d.*, (SELECT COUNT(*) FROM document_chunks c WHERE c.document_id = d.id) AS chunk_count " +
            "FROM documents d WHERE d.id = :id",
    )
    abstract fun observe(id: Long): Flow<DocumentWithCount?>

    @Query("SELECT * FROM document_chunks WHERE document_id = :documentId ORDER BY position")
    abstract suspend fun chunks(documentId: Long): List<DocumentChunkEntity>

    @Query("SELECT * FROM document_chunks ORDER BY document_id, position")
    abstract suspend fun allChunks(): List<DocumentChunkEntity>

    @Insert
    protected abstract suspend fun insertDocument(document: DocumentEntity): Long

    @Insert
    protected abstract suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    /** The document and all its chunks, or nothing. */
    @Transaction
    open suspend fun insertWithChunks(document: DocumentEntity, chunks: List<DocumentChunkEntity>): Long {
        val id = insertDocument(document)
        insertChunks(chunks.map { it.copy(documentId = id) })
        return id
    }

    @Query("UPDATE documents SET title = :title WHERE id = :id")
    abstract suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM documents WHERE id = :id")
    abstract suspend fun delete(id: Long)
}
