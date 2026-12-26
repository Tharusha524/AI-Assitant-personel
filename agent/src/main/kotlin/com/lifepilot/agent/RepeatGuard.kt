package com.lifepilot.agent

/**
 * Small models can fall into a loop and say the same sentence again and again. The model's
 * own repeat penalty only looks back a few dozen tokens, and one Sinhala sentence can be
 * longer than that, so loops are also caught here, on the text, in any language.
 */
internal object RepeatGuard {

    /** Shortest repeated piece counted as a loop; shorter repeats are normal writing. */
    const val MIN_REPEAT = 48

    /** Where the repeat begins if the last [MIN_REPEAT] characters of [text] were already said. */
    fun loopStart(text: String): Int? {
        if (text.length < 2 * MIN_REPEAT) return null
        val start = text.length - MIN_REPEAT
        val tail = text.substring(start)
        if (tail.isBlank()) return null
        return if (text.lastIndexOf(tail, start - 1) >= 0) start else null
    }
}
