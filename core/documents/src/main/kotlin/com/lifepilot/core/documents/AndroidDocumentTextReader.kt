package com.lifepilot.core.documents

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.DocumentLimits
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.DocumentReadException
import com.lifepilot.domain.knowledge.DocumentTextReader
import com.lifepilot.domain.knowledge.ExtractedDocument
import com.lifepilot.domain.knowledge.TextChunker
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject

/**
 * Reads a picked file through the content resolver. Nothing is copied or uploaded: only the
 * text is returned. PDFs are read one page at a time, with work files on storage instead of
 * in memory, so large files do not run a 3–4 GB phone out of memory.
 */
class AndroidDocumentTextReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DocumentTextReader {

    override suspend fun read(uri: String): ExtractedDocument = withContext(Dispatchers.IO) {
        val u = Uri.parse(uri)
        val resolver = context.contentResolver
        var name = u.lastPathSegment ?: "Document"
        var size = -1L
        runCatching {
            resolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        if (size > DocumentLimits.MAX_FILE_BYTES) throw DocumentReadException(DocumentReadError.TOO_LARGE)
        val kind = kindOf(name, resolver.getType(u)) ?: throw DocumentReadException(DocumentReadError.UNSUPPORTED)
        val title = name.substringBeforeLast('.').ifBlank { name }

        var counted = 0L
        val pages: List<String> = try {
            val stream = resolver.openInputStream(u) ?: throw DocumentReadException(DocumentReadError.UNREADABLE)
            // Counts what is really read: some apps report no size or a wrong one.
            LimitedInputStream(stream, DocumentLimits.MAX_FILE_BYTES).use { input ->
                val text = when (kind) {
                    DocumentKind.TEXT, DocumentKind.MARKDOWN -> listOf(decodeText(input.readBytes()))
                    DocumentKind.DOCX -> listOf(docxText(input) ?: throw DocumentReadException(DocumentReadError.UNREADABLE))
                    DocumentKind.PDF -> pdfPages(input)
                }
                if (size <= 0) input.skipToEnd()
                counted = input.count
                text
            }
        } catch (e: DocumentReadException) {
            throw e
        } catch (e: InvalidPasswordException) {
            throw DocumentReadException(DocumentReadError.PASSWORD, e)
        } catch (e: OutOfMemoryError) {
            throw DocumentReadException(DocumentReadError.TOO_LARGE)
        } catch (e: Exception) {
            throw DocumentReadException(DocumentReadError.UNREADABLE, e)
        }

        val chars = pages.sumOf { it.length }
        if (chars > DocumentLimits.MAX_CHARS) throw DocumentReadException(DocumentReadError.TOO_LARGE)
        if (pages.all { it.isBlank() }) throw DocumentReadException(DocumentReadError.NO_TEXT)
        ExtractedDocument(title, kind, if (size > 0) size else counted, pages, isPaged = kind == DocumentKind.PDF)
    }

    private fun pdfPages(input: InputStream): List<String> {
        PDFBoxResourceLoader.init(context)
        PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            if (doc.numberOfPages > MAX_PAGES) throw DocumentReadException(DocumentReadError.TOO_LARGE)
            val stripper = PDFTextStripper()
            var total = 0
            return (1..doc.numberOfPages).map { page ->
                stripper.startPage = page
                stripper.endPage = page
                TextChunker.unwrapLines(stripper.getText(doc)).also {
                    total += it.length
                    if (total > DocumentLimits.MAX_CHARS) throw DocumentReadException(DocumentReadError.TOO_LARGE)
                }
            }
        }
    }

    private companion object {
        const val MAX_PAGES = 1000
    }
}
