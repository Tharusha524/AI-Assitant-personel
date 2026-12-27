package com.lifepilot.domain.knowledge

/** A chunk before it is saved: its text and the page it starts on. */
data class ChunkDraft(val text: String, val page: Int?)

/**
 * Splits text into pieces of about [target] characters, breaking at paragraph ends, then at
 * sentence ends, then at spaces, and only cuts a word when there is nothing else. Each chunk
 * starts with the last [overlap] characters of the one before (at a word start), so a sentence
 * split across two chunks can still be found and understood.
 */
object TextChunker {
    const val TARGET = 1000
    const val OVERLAP = 150

    fun split(pages: List<String>, paged: Boolean, target: Int = TARGET, overlap: Int = OVERLAP): List<ChunkDraft> {
        require(target > overlap * 2) { "target must be well above overlap" }
        val result = mutableListOf<ChunkDraft>()
        pages.forEachIndexed { i, raw ->
            val page = if (paged) i + 1 else null
            val text = clean(raw)
            if (text.isEmpty()) return@forEachIndexed
            var start = 0
            while (start < text.length) {
                val end = if (text.length - start <= target) text.length else breakPoint(text, start, start + target)
                result += ChunkDraft(text.substring(start, end).trim(), page)
                if (end >= text.length) break
                start = overlapStart(text, start, end, overlap)
            }
        }
        return result.filter { it.text.isNotEmpty() }
    }

    /**
     * Each chunk's text for reading, without the words it repeats from the chunk before (the
     * overlap), so a document shown chunk by chunk reads like the original. Chunks on a new
     * page never overlap and are left as they are.
     */
    fun forReading(chunks: List<DocumentChunk>): List<String> = chunks.mapIndexed { i, chunk ->
        val previous = chunks.getOrNull(i - 1)
        if (previous == null || previous.page != chunk.page) chunk.text else withoutOverlap(previous.text, chunk.text)
    }

    internal fun withoutOverlap(previous: String, current: String): String {
        val max = minOf(OVERLAP + 50, previous.length, current.length)
        for (k in max downTo MIN_OVERLAP_MATCH) {
            if (previous.endsWith(current.substring(0, k))) return current.substring(k).trimStart()
        }
        return current
    }

    private const val MIN_OVERLAP_MATCH = 10

    /** Joins broken lines, keeps paragraph breaks, and drops control characters. */
    /**
     * PDFs keep the line breaks of the printed page, so a sentence can be cut in the middle.
     * A line that starts with a small letter continues the one before it, and is joined to it.
     */
    fun unwrapLines(text: String): String = text.replace(WRAPPED_LINE, " ")

    internal fun clean(text: String): String = text
        .replace("\r\n", "\n").replace('\r', '\n')
        .replace(CONTROL, "")
        .replace(SPACES, " ")
        .replace(TRAILING_SPACE, "\n")
        .replace(MANY_BREAKS, "\n\n")
        .trim()

    private fun breakPoint(text: String, start: Int, limit: Int): Int {
        val min = start + (limit - start) / 2
        text.lastIndexOf("\n\n", limit).takeIf { it >= min }?.let { return it + 2 }
        SENTENCE_END.findAll(text.substring(min, limit)).lastOrNull()?.let { return min + it.range.last + 1 }
        text.lastIndexOf('\n', limit).takeIf { it >= min }?.let { return it + 1 }
        text.lastIndexOf(' ', limit).takeIf { it >= min }?.let { return it + 1 }
        return limit
    }

    private fun overlapStart(text: String, start: Int, end: Int, overlap: Int): Int {
        val from = maxOf(start + 1, end - overlap)
        val space = text.indexOf(' ', from)
        return if (space in from until end) space + 1 else end
    }

    private val CONTROL = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]")
    private val SPACES = Regex("[ \\t\\u00A0]+")
    private val TRAILING_SPACE = Regex(" ?\\n ?")
    private val MANY_BREAKS = Regex("\\n{3,}")
    private val WRAPPED_LINE = Regex("(?<=[\\p{L}\\p{N},;)])[ \\t]*\\r?\\n[ \\t]*(?=\\p{Ll})")

    // ". ", "? ", "! " and the Sinhala full stop "෴" or "।" followed by a space or line end.
    private val SENTENCE_END = Regex("[.!?\\u0DF4\\u0964][\"')\\]]?(?=\\s)")
}
