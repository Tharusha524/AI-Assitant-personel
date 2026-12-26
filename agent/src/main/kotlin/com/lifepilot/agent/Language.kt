package com.lifepilot.agent

/** How the user wrote their message. */
enum class InputLanguage { ENGLISH, SINHALA, SINGLISH }

object LanguageDetector {

    /**
     * Common Sinhala words as typed in Latin letters. Two or more in one message is a strong
     * sign of Singlish; English text almost never contains them.
     */
    private val singlishWords = setOf(
        "mata", "mage", "mge", "oya", "oyage", "mama", "api", "eka", "ekak", "wada", "weda", "monawada", "mokakda",
        "karanna", "krnna", "karapan", "karala", "mathak", "mathaka", "heta", "ada", "anidda", "ude", "hawasa",
        "raa", "denna", "danna", "hadanna", "kiyanna", "pennanna", "thiyanawa", "thiyana", "neda", "nadda",
        "ne", "da", "ganna", "giya", "yanna", "enna", "puluwan", "epa", "hari", "kohomada", "mokada", "ithin",
        "kiyala", "gana", "wenuwen", "dawasa", "dawase", "sathiya", "masaya",
    )

    fun detect(text: String): InputLanguage {
        val sinhalaLetters = text.count { it in '\u0D80'..'\u0DFF' }
        val letters = text.count { it.isLetter() }
        if (letters > 0 && sinhalaLetters * 3 >= letters) return InputLanguage.SINHALA
        val words = text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val hits = words.count { it in singlishWords }
        return if (hits >= 2 || words.size <= 3 && hits >= 1 && words.any { it.endsWith("nna") }) {
            InputLanguage.SINGLISH
        } else {
            InputLanguage.ENGLISH
        }
    }
}
