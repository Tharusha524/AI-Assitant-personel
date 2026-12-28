package com.lifepilot.agent.phone

import com.lifepilot.agent.TextMatch
import com.lifepilot.domain.phone.PhoneApp

/** Finds the app a user means, allowing for how speech is written down ("You Tube", "What's App"). */
internal object AppFinder {
    /** Common names that differ from the app's own; tried only when the name itself is not found. */
    private val otherNames = mapOf(
        "gallery" to listOf("photos"), "photos" to listOf("gallery"),
        "browser" to listOf("chrome", "internet"), "internet" to listOf("chrome", "browser"),
        "dialer" to listOf("phone"), "sms" to listOf("messages"), "message" to listOf("messages"),
        "playstore" to listOf("googleplaystore"), "maps" to listOf("googlemaps"),
        "යූටියුබ්" to listOf("youtube"), "වට්ස්ඇප්" to listOf("whatsapp"), "ෆේස්බුක්" to listOf("facebook"),
        "කැමරාව" to listOf("camera"), "කැමරා" to listOf("camera"),
    )

    private fun squash(text: String) = text.lowercase().filter { it.isLetterOrDigit() || it.category == CharCategory.NON_SPACING_MARK || it.category == CharCategory.COMBINING_SPACING_MARK }

    fun find(name: String, apps: List<PhoneApp>): TextMatch.Result<PhoneApp> {
        val wanted = squash(name)
        if (wanted.isEmpty()) return TextMatch.Result.None
        exact(wanted, apps)?.let { return it }
        otherNames[wanted]?.forEach { other -> exact(other, apps)?.let { return it } }
        val byWords = TextMatch.best(name, apps) { it.label }
        if (byWords !is TextMatch.Result.None) return byWords
        // One or two letters wrong ("instgram"), only for names long enough to be sure.
        val allowed = if (wanted.length >= 8) 2 else if (wanted.length >= 5) 1 else 0
        val near = apps.filter { allowed > 0 && distance(wanted, squash(it.label)) <= allowed }
        return result(near) ?: TextMatch.Result.None
    }

    private fun exact(wanted: String, apps: List<PhoneApp>) = result(apps.filter { squash(it.label) == wanted })

    private fun result(found: List<PhoneApp>): TextMatch.Result<PhoneApp>? = when (found.size) {
        0 -> null
        1 -> TextMatch.Result.One(found.single())
        else -> TextMatch.Result.Several(found.take(4))
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }
}
