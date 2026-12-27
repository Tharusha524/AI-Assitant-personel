package com.lifepilot.agent.knowledge

import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.domain.knowledge.KnowledgeSearch
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.knowledge.SearchHit
import com.lifepilot.domain.knowledge.TextChunker
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Where a piece of text given to the model came from, so the answer can say so. */
data class SourceRef(
    val source: KnowledgeSource,
    val itemId: Long,
    val title: String,
    val page: Int? = null,
    val chunkIndex: Int? = null,
)

data class Source(val ref: SourceRef, val text: String)

/** Text from one document for a whole-document task, and whether all of it fitted. */
data class Overview(val title: String, val parts: List<Source>, val complete: Boolean)

/**
 * Picks the text the model reads. A phone model sees about 2,000 tokens at once, so only the
 * parts that matter are given: the best search hits for a question, or evenly spread parts
 * of a document for a summary. Everything stays on the phone.
 */
class SourcePicker @Inject constructor(
    private val search: KnowledgeSearch,
    private val documents: DocumentRepository,
) {
    /** The best matches for [question] within [budgetChars]; only one document if [documentId] is set. */
    suspend fun forQuestion(question: String, documentId: Long?, budgetChars: Int, maxSources: Int = MAX_SOURCES): List<Source> {
        val hits = if (documentId != null) search.searchDocument(documentId, question, maxSources * 2) else search.search(question, limit = maxSources * 2)
        return fit(hits, budgetChars, maxSources)
    }

    /** Parts of a document spread from start to end, as many as fit in [budgetChars]. */
    suspend fun overview(documentId: Long, budgetChars: Int): Overview? {
        val doc = documents.observeDocument(documentId).first() ?: return null
        val chunks = documents.chunks(documentId)
        val texts = TextChunker.forReading(chunks)
        if (chunks.isEmpty()) return Overview(doc.title, emptyList(), complete = true)
        fun source(i: Int, text: String) = Source(SourceRef(KnowledgeSource.DOCUMENT, doc.id, doc.title, chunks[i].page, chunks[i].index), text)

        if (texts.sumOf { it.length + SEPARATOR } <= budgetChars) {
            return Overview(doc.title, texts.mapIndexed(::source), complete = true)
        }
        val average = texts.sumOf { it.length } / texts.size + SEPARATOR
        val count = (budgetChars / average).coerceIn(1, texts.size)
        val picked = (0 until count).map { it * texts.size / count }.distinct()
        val share = budgetChars / picked.size - SEPARATOR
        return Overview(doc.title, picked.map { source(it, cut(texts[it], share)) }, complete = false)
    }

    private fun fit(hits: List<SearchHit>, budgetChars: Int, maxSources: Int): List<Source> {
        val out = mutableListOf<Source>()
        var left = budgetChars
        for (hit in hits) {
            if (out.size >= maxSources || left < MIN_PART) break
            val item = hit.item
            val text = cut(listOf(item.title, item.text).filter { it.isNotBlank() }.distinct().joinToString("\n"), left - SEPARATOR)
            out += Source(SourceRef(item.source, item.itemId, item.title, item.page, item.chunkIndex), text)
            left -= text.length + SEPARATOR
        }
        return out
    }

    companion object {
        const val MAX_SOURCES = 4
        private const val SEPARATOR = 30
        private const val MIN_PART = 200

        /** Cuts at a sentence or word edge, never in the middle of a word. */
        internal fun cut(text: String, max: Int): String {
            if (text.length <= max) return text
            val window = text.take(max)
            val sentence = maxOf(window.lastIndexOf(". "), window.lastIndexOf(".\n"), window.lastIndexOf('\n'))
            val end = if (sentence > max / 2) sentence + 1 else window.lastIndexOf(' ').takeIf { it > max / 2 } ?: max
            return window.take(end).trimEnd() + " …"
        }
    }
}

/** Numbers the sources for the prompt: "[1] (Biology, page 2) text". */
internal fun List<Source>.forPrompt(): String = mapIndexed { i, s ->
    val where = listOfNotNull(s.ref.title.ifBlank { null }, s.ref.page?.let { "page $it" }).joinToString(", ")
    val kind = when (s.ref.source) {
        KnowledgeSource.NOTE -> "note"
        KnowledgeSource.MEMORY -> "memory"
        KnowledgeSource.DOCUMENT -> "document"
    }
    "[${i + 1}] ($kind${if (where.isNotEmpty()) ": $where" else ""})\n${s.text}"
}.joinToString("\n\n")
