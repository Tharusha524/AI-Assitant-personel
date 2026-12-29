package com.lifepilot.domain.knowledge

import kotlin.math.ln

enum class KnowledgeSource { NOTE, MEMORY, DOCUMENT }

/** Something that can be searched: a note, a memory, or one chunk of a document. */
data class SearchItem(
    val source: KnowledgeSource,
    /** The note, memory or document id. */
    val itemId: Long,
    val title: String,
    val text: String,
    val chunkIndex: Int? = null,
    val page: Int? = null,
)

data class SearchHit(
    val item: SearchItem,
    val score: Double,
    val snippet: String,
    /** Found because it means something similar; it has none of the words. */
    val byMeaning: Boolean = false,
)

/**
 * Keyword search with BM25 ranking: rare words count more than common ones, and a short text
 * that mentions a word counts more than a long one. Works in any script, including Sinhala
 * (vowel signs stay part of their word). Needs no model, so it always works and is instant.
 */
object KeywordSearch {
    private const val K1 = 1.2
    private const val B = 0.75

    /** Words this short only match whole words; longer ones also match words they start. */
    private const val PREFIX_MIN = 4
    private const val TITLE_WEIGHT = 2

    fun search(query: String, items: List<SearchItem>, limit: Int = 20): List<SearchHit> {
        val terms = tokens(query).filter { it !in STOP_WORDS }.distinct()
        if (terms.isEmpty() || items.isEmpty()) return emptyList()
        // The title counts twice, so a note named "Python" ranks above one that mentions it once.
        val docs = items.map { item -> List(TITLE_WEIGHT) { tokens(item.title) }.flatten() + tokens(item.text) }
        val docStems = docs.map { doc -> doc.map(::stem) }
        val avgLength = docs.sumOf { it.size }.toDouble() / docs.size
        val n = docs.size

        val matchesPerTerm = terms.map { term ->
            val termStem = stem(term)
            docs.indices.map { d ->
                val words = docs[d]
                val stems = docStems[d]
                words.indices.count { w -> matches(words[w], stems[w], term, termStem) }
            }
        }
        val idf = matchesPerTerm.map { counts ->
            val df = counts.count { it > 0 }
            ln(1 + (n - df + 0.5) / (df + 0.5))
        }
        return items.indices.mapNotNull { i ->
            val length = docs[i].size.coerceAtLeast(1)
            var score = 0.0
            var matched = 0
            terms.indices.forEach { t ->
                val tf = matchesPerTerm[t][i]
                if (tf > 0) {
                    matched++
                    score += idf[t] * tf * (K1 + 1) / (tf + K1 * (1 - B + B * length / avgLength))
                }
            }
            if (matched == 0) return@mapNotNull null
            // Texts with all the words come before texts with only some.
            score *= 1.0 + matched.toDouble() / terms.size
            SearchHit(items[i], score, snippet(items[i].text, terms))
        }.sortedByDescending { it.score }.take(limit)
    }

    internal fun matches(word: String, term: String): Boolean = matches(word, stem(word), term, stem(term))

    private fun matches(word: String, wordStem: String, term: String, termStem: String): Boolean =
        word == term || (term.length >= PREFIX_MIN && word.startsWith(term)) || wordStem == termStem

    /** Lower-case words; letters, digits and joining marks (Sinhala vowel signs, ZWJ) stay together. */
    internal fun tokens(text: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) out += current.toString()
            current.clear()
        }
        for (c in text) {
            if (isWordChar(c)) current.append(c.lowercaseChar()) else flush()
        }
        flush()
        return out
    }

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '\u200D' || c == '_' || when (Character.getType(c)) {
        Character.NON_SPACING_MARK.toInt(), Character.COMBINING_SPACING_MARK.toInt(), Character.ENCLOSING_MARK.toInt() -> true
        else -> false
    }

    /**
     * A light English stem, the same for a word's common forms: "plan", "plans", "planned", "planning"
     * -> "plan"; "rebase", "rebased", "rebasing" -> "rebas". Other scripts unchanged.
     */
    private fun stem(word: String): String {
        if (word.length <= 3 || !word.all { it in 'a'..'z' }) return word
        var s = when {
            word.endsWith("ies") -> word.dropLast(3) + "y"
            word.endsWith("ing") -> word.dropLast(3)
            word.endsWith("ed") -> word.dropLast(2)
            word.endsWith("es") -> word.dropLast(2)
            word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
            else -> word
        }
        if (s.length < 3) s = word
        if (s.length > 3 && s.endsWith('e')) s = s.dropLast(1) // "rebase" and "rebasing" -> "rebas"
        if (s.length > 3 && s.last() == s[s.length - 2] && s.last() !in "aeioulsz") s = s.dropLast(1) // "plann" -> "plan"
        return s
    }

    /** About [SNIPPET] characters around the first matching word, cut at word edges. */
    internal fun snippet(text: String, terms: List<String>): String {
        val flat = text.replace(Regex("\\s+"), " ").trim()
        if (flat.length <= SNIPPET) return flat
        var at = -1
        Regex("[\\p{L}\\p{M}\\p{N}_\\u200D]+").findAll(flat).firstOrNull { m -> terms.any { matches(m.value.lowercase(), it) } }
            ?.let { at = it.range.first }
        if (at < 0) return flat.take(SNIPPET).substringBeforeLast(' ') + "…"
        var start = maxOf(0, at - SNIPPET / 3)
        if (start > 0) start = flat.indexOf(' ', start).let { if (it in start until at) it + 1 else start }
        var end = minOf(flat.length, start + SNIPPET)
        if (end < flat.length) end = flat.lastIndexOf(' ', end).let { if (it > at) it else end }
        return (if (start > 0) "…" else "") + flat.substring(start, end).trim() + (if (end < flat.length) "…" else "")
    }

    private const val SNIPPET = 160

    private val STOP_WORDS = setOf(
        "a", "an", "the", "and", "or", "of", "to", "in", "on", "at", "for", "is", "are", "was", "be", "it",
        "my", "me", "i", "what", "about", "with", "do", "did", "how", "where", "when", "which", "that", "this",
    )
}
