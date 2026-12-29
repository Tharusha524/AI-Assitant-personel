package com.lifepilot.domain.knowledge

import com.lifepilot.domain.ai.MemoryRepository
import com.lifepilot.domain.repository.NoteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

/**
 * Searches everything the user wrote or imported: notes, what the assistant remembers, and
 * documents. The Documents screen and the assistant both use this, so they find the same things.
 */
class KnowledgeSearch @Inject constructor(
    private val notes: NoteRepository,
    private val memories: MemoryRepository,
    private val documents: DocumentRepository,
    /** Only finds something when the user added a meaning model; words always work. */
    private val meaning: MeaningIndex? = null,
) {
    suspend fun search(query: String, sources: Set<KnowledgeSource> = KnowledgeSource.entries.toSet(), limit: Int = 20): List<SearchHit> {
        if (query.isBlank()) return emptyList()
        return find(query, items(sources), limit)
    }

    /** Set while texts are being made ready for search by meaning. */
    val preparing: Flow<IndexProgress?> get() = meaning?.progress ?: flowOf(null)

    /** Words only: the instant first answer while [search] also looks at the meaning. */
    suspend fun searchWords(query: String, limit: Int = 20): List<SearchHit> =
        if (query.isBlank()) emptyList() else KeywordSearch.search(query, items(KnowledgeSource.entries.toSet()), limit)

    /** Gets everything ready for search by meaning. Slow the first time; does nothing without a model. */
    suspend fun prepareMeaning() {
        meaning?.build(items(KnowledgeSource.entries.toSet()))
    }

    private suspend fun find(query: String, items: List<SearchItem>, limit: Int): List<SearchHit> =
        MeaningMerge.merge(KeywordSearch.search(query, items, limit), items, meaning?.closeness(query, items), limit)

    /** Only the chunks of one document, for questions about it. */
    suspend fun searchDocument(documentId: Long, query: String, limit: Int): List<SearchHit> {
        val doc = documents.observeDocument(documentId).first() ?: return emptyList()
        val items = documents.chunks(documentId).map { SearchItem(KnowledgeSource.DOCUMENT, doc.id, doc.title, it.text, it.index, it.page) }
        return find(query, items, limit)
    }

    private suspend fun items(sources: Set<KnowledgeSource>): List<SearchItem> = buildList {
        if (KnowledgeSource.NOTE in sources) {
            notes.observeNotes().first().forEach { add(SearchItem(KnowledgeSource.NOTE, it.id, it.title, it.body)) }
        }
        if (KnowledgeSource.MEMORY in sources) {
            memories.observeMemories().first().forEach { add(SearchItem(KnowledgeSource.MEMORY, it.id, "", it.text)) }
        }
        if (KnowledgeSource.DOCUMENT in sources) {
            val titles = documents.observeDocuments().first().associate { it.id to it.title }
            documents.allChunks().forEach { chunk ->
                titles[chunk.documentId]?.let { add(SearchItem(KnowledgeSource.DOCUMENT, chunk.documentId, it, chunk.text, chunk.index, chunk.page)) }
            }
        }
    }
}
