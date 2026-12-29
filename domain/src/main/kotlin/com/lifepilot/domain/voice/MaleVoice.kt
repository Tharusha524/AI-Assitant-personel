package com.lifepilot.domain.voice

/**
 * Robo speaks with a man's voice. Android does not say which voices are male, so the known ones
 * are listed by name, best first. The US ones were checked by measuring their pitch on the phone.
 */
object MaleVoice {
    private val GOOGLE = listOf(
        "en-us-x-tpd", "en-us-x-iom", "en-us-x-iol",
        "en-gb-x-rjs", "en-gb-x-gbb", "en-gb-x-gbd",
        "en-in-x-end", "en-in-x-ene", "en-au-x-aub", "en-au-x-aud",
    )

    /** Samsung ends its male voices in m00, m01 and so on. */
    private val SAMSUNG = Regex("en-\\w+-SMTm\\d+", RegexOption.IGNORE_CASE)

    /** How much deeper another voice is made when the phone has no male one. 1.0 is unchanged. */
    const val DEEPER = 0.8f

    /** [installed] are the English voices that work without internet; null if none is male. */
    fun pick(installed: Collection<String>): String? =
        GOOGLE.firstNotNullOfOrNull { known -> installed.firstOrNull { it.startsWith(known, ignoreCase = true) } }
            ?: installed.firstOrNull { SAMSUNG.matches(it) }
}
