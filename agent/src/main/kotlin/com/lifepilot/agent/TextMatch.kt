package com.lifepilot.agent

/**
 * Finds the item a user means from a few words ("the dentist one" → "Book dentist").
 * Exact and whole-word matches win; if two items are about as good, the user is asked.
 */
object TextMatch {

    sealed interface Result<out T> {
        data object None : Result<Nothing>
        data class One<T>(val item: T) : Result<T>
        data class Several<T>(val items: List<T>) : Result<T>
    }

    private val stopWords = setOf(
        "the", "a", "an", "my", "to", "task", "one", "that", "this", "about", "for", "of", "habit", "note",
        "eka", "ekak", "mage", "මගේ", "එක",
    )

    private fun words(text: String): List<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() && it !in stopWords }

    fun score(query: String, candidate: String): Double {
        val q = query.trim().lowercase()
        val c = candidate.trim().lowercase()
        if (q.isEmpty() || c.isEmpty()) return 0.0
        if (q == c) return 1.0
        val qWords = words(q)
        if (qWords.isEmpty()) return 0.0
        val cWords = words(c)
        if (cWords.isEmpty()) return 0.0
        // Share of the query's words found in the candidate (whole word, or as a word start).
        val hits = qWords.count { w -> cWords.any { it == w || it.startsWith(w) && w.length >= 3 } }
        val coverage = hits.toDouble() / qWords.size
        if (hits == 0) return if (c.contains(q)) 0.5 else 0.0
        // Prefer short candidates when coverage is equal ("Gym" over "Pay gym membership").
        val tightness = hits.toDouble() / cWords.size
        return 0.75 * coverage + 0.2 * tightness + if (c.contains(q)) 0.05 else 0.0
    }

    fun <T> best(query: String, items: List<T>, text: (T) -> String): Result<T> {
        val ranked = items.map { it to score(query, text(it)) }.filter { it.second >= MIN_SCORE }.sortedByDescending { it.second }
        if (ranked.isEmpty()) return Result.None
        val top = ranked.first()
        val close = ranked.takeWhile { top.second - it.second < AMBIGUITY_GAP }
        return if (close.size == 1 || top.second == 1.0 && ranked.getOrNull(1)?.second != 1.0) {
            Result.One(top.first)
        } else {
            Result.Several(close.take(MAX_OPTIONS).map { it.first })
        }
    }

    private const val MIN_SCORE = 0.5
    private const val AMBIGUITY_GAP = 0.1
    private const val MAX_OPTIONS = 4
}
