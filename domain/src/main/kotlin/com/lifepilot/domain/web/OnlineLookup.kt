package com.lifepilot.domain.web

/** The start of one encyclopedia article. [url] is where the user can read all of it. */
data class WebArticle(val title: String, val text: String, val url: String)

sealed interface LookupResult {
    /** Best match first. */
    data class Found(val articles: List<WebArticle>) : LookupResult
    data object NothingFound : LookupResult

    /** No internet, or the site did not answer. */
    data object Unavailable : LookupResult
}

/**
 * Looks something up in Wikipedia. This is the only thing in LifePilot that uses the internet.
 * It may only be called when the user has turned [com.lifepilot.domain.ai.AiSettings.onlineLookup]
 * on, and it sends nothing but [find]'s search words.
 */
interface OnlineLookup {
    suspend fun find(query: String, sinhala: Boolean): LookupResult
}
