package com.lifepilot.domain.knowledge

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns text into numbers (a vector of length 1) with a small optional model on the phone.
 * Texts that mean similar things get similar vectors, even with no word in common.
 */
interface TextEmbedder {
    /** Names the model now in use; null when the user has not added one. */
    suspend fun modelId(): String?

    /** For a text that can be found; null if it could not be read. */
    suspend fun passage(text: String): FloatArray?

    /** For what the user searches for. */
    suspend fun query(text: String): FloatArray?
}

/** Keeps the vectors between app starts. They can always be made again from the texts. */
interface VectorStore {
    suspend fun load(modelId: String): Map<String, FloatArray>
    suspend fun save(modelId: String, vectors: Map<String, FloatArray>)
    suspend fun clear()
}

/** How many texts are ready for meaning search. */
data class IndexProgress(val done: Int, val total: Int)

/**
 * The vectors of everything searchable. Making one takes a phone about a second for a page of
 * text, so [build] does it ahead of time and only for new or changed texts; searching compares
 * vectors, which is instant.
 */
@Singleton
class MeaningIndex @Inject constructor(
    private val embedder: TextEmbedder,
    private val store: VectorStore,
) {
    private val buildLock = Mutex()
    private val loadLock = Mutex()
    private var model: String? = null
    @Volatile private var vectors: Map<String, FloatArray> = emptyMap()
    @Volatile private var neutral: List<FloatArray> = emptyList()

    private val _progress = MutableStateFlow<IndexProgress?>(null)

    /** Null when nothing is being prepared. */
    val progress: StateFlow<IndexProgress?> = _progress.asStateFlow()

    /**
     * Prepares every text not yet ready and forgets those that are gone. [items] must be all
     * searchable texts. Stops when the caller is cancelled; what was made so far is kept.
     */
    suspend fun build(items: List<SearchItem>) = buildLock.withLock {
        val id = current() ?: return@withLock
        val texts = items.associate { key(it) to passageText(it) }.filterValues { it.isNotBlank() }
        // Deleted texts leave no trace here either.
        val kept = vectors.filterKeys { it in texts }
        var changed = kept.size != vectors.size
        vectors = kept
        val missing = texts.filterKeys { it !in kept }
        var unsaved = 0
        try {
            var done = 0
            for ((key, text) in missing) {
                currentCoroutineContext().ensureActive()
                _progress.value = IndexProgress(kept.size + done, texts.size)
                val vector = embedder.passage(text)
                done++
                if (vector == null) continue
                if (embedder.modelId() != id) return@withLock // the model was changed or removed meanwhile
                vectors = vectors + (key to vector)
                changed = true
                if (++unsaved >= SAVE_EVERY) {
                    store.save(id, vectors)
                    unsaved = 0
                    changed = false
                }
            }
        } finally {
            _progress.value = null
            if (changed) withContext(NonCancellable) {
                if (embedder.modelId() == id) store.save(id, vectors)
            }
        }
    }

    /** Forgets everything, for "delete all data". */
    suspend fun clear() = buildLock.withLock {
        loadLock.withLock {
            vectors = emptyMap()
            store.clear()
        }
    }

    /**
     * How close each item is to [query] in meaning, for the items that are ready; the rest are
     * null. Null as a whole when there is no model.
     *
     * Some texts (often short ones) look close to every query. So each text's closeness to a few
     * neutral queries is taken off: 0 means "no closer than to anything else".
     */
    suspend fun closeness(query: String, items: List<SearchItem>): List<Double?>? {
        if (current() == null) return null
        val ready = vectors
        if (ready.isEmpty()) return null
        val q = embedder.query(query) ?: return null
        if (neutral.isEmpty()) neutral = NEUTRAL.mapNotNull { embedder.query(it) }
        val base = neutral
        return items.map { item ->
            ready[key(item)]?.let { v -> dot(q, v) - if (base.isEmpty()) 0.0 else base.sumOf { dot(it, v) } / base.size }
        }
    }

    /** The model in use, with its saved vectors loaded; null without a model. */
    private suspend fun current(): String? = loadLock.withLock {
        val id = embedder.modelId()
        if (id != model) {
            vectors = if (id == null) emptyMap() else store.load(id)
            model = id
            neutral = emptyList()
        }
        id
    }

    companion object {
        private const val SAVE_EVERY = 25

        /** Queries with nothing to do with everyday notes, and two that mean nothing at all. */
        private val NEUTRAL = listOf(
            "dinosaurs", "asdfgh", "election results", "stock market crash", "zebra", "qwe zxc", "painting the fence", "වලස්",
        )

        internal fun passageText(item: SearchItem): String =
            listOf(item.title, item.text).filter { it.isNotBlank() }.joinToString("\n")

        /** The same text always has the same key, so a changed note is prepared again. */
        internal fun key(item: SearchItem): String =
            MessageDigest.getInstance("SHA-256").digest(passageText(item).toByteArray()).joinToString("") { "%02x".format(it) }

        private fun dot(a: FloatArray, b: FloatArray): Double {
            if (a.size != b.size) return 0.0
            var sum = 0.0
            for (i in a.indices) sum += a[i] * b[i]
            return sum
        }
    }
}

/** Puts the results of word search and meaning search into one list. */
internal object MeaningMerge {
    /**
     * Measured on a Galaxy A21s with multilingual-e5-small, 40 notes and 60 searches, English and
     * Sinhala (see TESTING_REPORT.md): closer than this is usually related, and none of the
     * unrelated searches held back for checking reached it.
     */
    const val MIN_CLOSENESS = 0.045

    /** Only texts about as close as the closest one. */
    const val MAX_BEHIND = 0.015

    /** A small model is sometimes wrong, so it adds only a few. */
    const val MAX_FOUND = 3

    /** The usual constant of reciprocal rank fusion: a place in either list counts, first places most. */
    private const val RANK_OFFSET = 60.0

    /** Positions in [closeness] that are related to the query, closest first. */
    fun related(closeness: List<Double?>): List<Int> {
        val best = closeness.maxOfOrNull { it ?: Double.NEGATIVE_INFINITY } ?: return emptyList()
        return closeness.indices
            .filter { i -> closeness[i].let { it != null && it >= MIN_CLOSENESS && it >= best - MAX_BEHIND } }
            .sortedByDescending { closeness[it] }
            .take(MAX_FOUND)
    }

    fun merge(words: List<SearchHit>, items: List<SearchItem>, closeness: List<Double?>?, limit: Int): List<SearchHit> {
        if (closeness == null) return words.take(limit)
        val found = related(closeness).map { items[it] }
        val byItem = words.associateBy { it.item }
        val wordRank = words.withIndex().associate { (i, hit) -> hit.item to i }
        val meaningRank = found.withIndex().associate { (i, item) -> item to i }
        fun score(item: SearchItem) = listOfNotNull(wordRank[item], meaningRank[item]).sumOf { 1 / (RANK_OFFSET + it) }
        return (words.map { it.item } + found).distinct()
            .map { item ->
                byItem[item]?.copy(score = score(item))
                    ?: SearchHit(item, score(item), KeywordSearch.snippet(item.text, emptyList()), byMeaning = true)
            }
            .sortedByDescending { it.score }
            .take(limit)
    }
}
