package com.lifepilot.agent

/**
 * A short spoken "yes" or "no" to a question the assistant asked (delete this task?), so a
 * voice-only screen like RoboFace works without tapping. Anything longer is a new request.
 */
object SpokenAnswer {
    private val YES = setOf(
        "yes", "yeah", "yep", "yup", "ok", "okay", "sure", "do it", "go ahead", "confirm", "please do",
        "ow", "hari", "හරි", "ඔව්",
    )
    private val NO = setOf(
        "no", "nope", "nah", "cancel", "stop", "don't", "do not", "never mind", "leave it",
        "epa", "nae", "එපා", "නෑ", "නැහැ",
    )

    /** True for yes, false for no, null when it is neither (or too long to be just an answer). */
    fun of(text: String): Boolean? {
        val words = text.lowercase().replace(Regex("[^\\p{L}\\p{M}' ]+"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > 4) return null
        val said = words.joinToString(" ")
        // "yes please", "ok do it", "no thanks": the answer word comes first.
        fun starts(set: Set<String>) = set.any { said == it || said.startsWith("$it ") }
        return when {
            starts(NO) -> false
            starts(YES) -> true
            else -> null
        }
    }
}
