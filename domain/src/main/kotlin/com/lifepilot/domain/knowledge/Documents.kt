package com.lifepilot.domain.knowledge

import kotlinx.coroutines.flow.Flow
import java.time.Instant

enum class DocumentKind { TEXT, MARKDOWN, PDF, DOCX }

/** A file the user imported. Its text is kept in [DocumentChunk]s; the file itself is not kept. */
data class Document(
    val id: Long,
    val title: String,
    val kind: DocumentKind,
    val sizeBytes: Long,
    /** Pages for a PDF; null for other kinds. */
    val pageCount: Int?,
    val charCount: Int,
    val chunkCount: Int,
    val addedAt: Instant,
)

/** A piece of a document's text, small enough to search and to give the model. */
data class DocumentChunk(
    val id: Long,
    val documentId: Long,
    /** Position in the document, from 0. */
    val index: Int,
    val text: String,
    /** The PDF page it starts on (from 1); null for other kinds. */
    val page: Int?,
)

/** Text read from a file: one entry per page for a PDF, a single entry otherwise. */
data class ExtractedDocument(
    val title: String,
    val kind: DocumentKind,
    val sizeBytes: Long,
    val pages: List<String>,
    val isPaged: Boolean,
) {
    val charCount: Int get() = pages.sumOf { it.length }
}

enum class DocumentReadError {
    /** Not a TXT, Markdown, PDF or DOCX file. */
    UNSUPPORTED,

    /** Bigger than [DocumentLimits.MAX_FILE_BYTES] or more text than [DocumentLimits.MAX_CHARS]. */
    TOO_LARGE,

    /** No text inside: usually a scanned PDF (pictures of pages). */
    NO_TEXT,

    /** The PDF is locked with a password. */
    PASSWORD,

    /** The file could not be opened or is damaged. */
    UNREADABLE,
}

class DocumentReadException(val error: DocumentReadError, cause: Throwable? = null) :
    Exception("Cannot read document: $error", cause)

/** Reads the text out of a file the user picked. [uri] is the picker's content URI. */
interface DocumentTextReader {
    /** Throws [DocumentReadException]. */
    suspend fun read(uri: String): ExtractedDocument
}

object DocumentLimits {
    const val MAX_FILE_BYTES = 25L * 1024 * 1024

    /** About 300 pages of ordinary text. */
    const val MAX_CHARS = 600_000
    const val MAX_TITLE = 120
}

interface DocumentRepository {
    /** Newest first. */
    fun observeDocuments(): Flow<List<Document>>
    fun observeDocument(id: Long): Flow<Document?>

    /** In reading order. */
    suspend fun chunks(documentId: Long): List<DocumentChunk>

    /** Every chunk of every document, for search. */
    suspend fun allChunks(): List<DocumentChunk>

    /** Splits the text into chunks and saves everything in one transaction. Returns the new id. */
    suspend fun add(document: ExtractedDocument): Long
    suspend fun rename(id: Long, title: String)

    /** Deletes the document and all its chunks. */
    suspend fun delete(id: Long)
}
