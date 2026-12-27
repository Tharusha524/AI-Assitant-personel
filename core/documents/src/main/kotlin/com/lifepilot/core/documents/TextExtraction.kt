package com.lifepilot.core.documents

import android.util.Xml
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.DocumentLimits
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.DocumentReadException
import java.io.FilterInputStream
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** Which reader a file needs, from its name and type. Null when it is not supported. */
internal fun kindOf(fileName: String, mimeType: String?): DocumentKind? {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        ext == "pdf" || mimeType == "application/pdf" -> DocumentKind.PDF
        ext == "docx" || mimeType == DOCX_MIME -> DocumentKind.DOCX
        ext == "md" || ext == "markdown" || mimeType == "text/markdown" -> DocumentKind.MARKDOWN
        ext in TEXT_EXTENSIONS || mimeType?.startsWith("text/") == true -> DocumentKind.TEXT
        else -> null
    }
}

internal const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

/** Code and data files are plain text too, which helps the developer helper. */
private val TEXT_EXTENSIONS = setOf("txt", "text", "log", "csv", "json", "xml", "kt", "java", "py", "js", "ts", "sql", "html", "css", "yaml", "yml")

/**
 * Text from bytes: a byte-order mark wins; otherwise strict UTF-8, and if that fails,
 * Windows-1252 (older files from Windows), which never fails.
 */
internal fun decodeText(bytes: ByteArray): String {
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        String(bytes, Charset.forName("windows-1252"))
    }
}

/**
 * The text of a Word (.docx) file: paragraphs become lines, tabs and line breaks are kept.
 * A .docx is a zip; the text is in word/document.xml. Returns null if that part is missing.
 */
/** The caller closes [input]; the zip reader is left open so the caller can keep counting bytes. */
internal fun docxText(input: InputStream): String? {
    val zip = ZipInputStream(input)
    while (true) {
        val entry = zip.nextEntry ?: return null
        if (entry.name == "word/document.xml") return documentXmlText(zip)
    }
}

private fun documentXmlText(input: InputStream): String {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(input, "UTF-8")
    val out = StringBuilder()
    var inText = false
    while (true) {
        when (parser.next()) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "w:t" -> inText = true
                "w:tab" -> out.append('\t')
                "w:br", "w:cr" -> out.append('\n')
            }
            XmlPullParser.END_TAG -> when (parser.name) {
                "w:t" -> inText = false
                "w:p" -> out.append('\n')
            }
            XmlPullParser.TEXT -> if (inText) {
                out.append(parser.text)
                // A small zip can unpack to a huge text; stop early instead of running out of memory.
                if (out.length > DocumentLimits.MAX_CHARS) throw DocumentReadException(DocumentReadError.TOO_LARGE)
            }
            XmlPullParser.END_DOCUMENT -> return out.toString()
        }
    }
}

/** Counts the bytes read and refuses to read past [limit], whatever size the file claimed. */
internal class LimitedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
    var count = 0L
        private set

    override fun read(): Int = super.read().also { if (it >= 0) add(1) }

    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) add(it.toLong()) }

    override fun skip(n: Long): Long = super.skip(n).also { add(it) }

    override fun markSupported() = false

    /** Reads the rest, to learn the real size. */
    fun skipToEnd() {
        val buffer = ByteArray(16 * 1024)
        while (read(buffer) >= 0) Unit
    }

    private fun add(n: Long) {
        count += n
        if (count > limit) throw DocumentReadException(DocumentReadError.TOO_LARGE)
    }
}
