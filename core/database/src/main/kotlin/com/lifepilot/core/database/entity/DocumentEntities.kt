package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** An imported file's details. Its text is in [DocumentChunkEntity]; the file itself is not kept. */
@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val kind: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "page_count") val pageCount: Int?,
    @ColumnInfo(name = "char_count") val charCount: Int,
    @ColumnInfo(name = "added_at") val addedAt: Long,
)

@Entity(
    tableName = "document_chunks",
    foreignKeys = [
        ForeignKey(entity = DocumentEntity::class, parentColumns = ["id"], childColumns = ["document_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["document_id", "position"], unique = true)],
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "document_id") val documentId: Long,
    val position: Int,
    val text: String,
    val page: Int?,
)

/** A document with how many chunks it has. */
data class DocumentWithCount(
    val id: Long,
    val title: String,
    val kind: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "page_count") val pageCount: Int?,
    @ColumnInfo(name = "char_count") val charCount: Int,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "chunk_count") val chunkCount: Int,
)
