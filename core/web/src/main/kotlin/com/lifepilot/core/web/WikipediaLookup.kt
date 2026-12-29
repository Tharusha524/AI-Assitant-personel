package com.lifepilot.core.web

import com.lifepilot.domain.web.LookupResult
import com.lifepilot.domain.web.OnlineLookup
import com.lifepilot.domain.web.WebArticle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Wikipedia's free public search. One request per question, over HTTPS, with only the search
 * words in it: no account, no cookies, nothing about the user or the phone. Questions are never
 * written to the log.
 */
@Singleton
class WikipediaLookup @Inject constructor() : OnlineLookup {

    override suspend fun find(query: String, sinhala: Boolean): LookupResult {
        val body = try {
            withTimeoutOrNull(TOTAL_MS) { withContext(Dispatchers.IO) { get(address(query, sinhala)) } }
        } catch (_: IOException) {
            null
        } ?: return LookupResult.Unavailable
        val articles = WikipediaAnswer.parse(body) ?: return LookupResult.Unavailable
        return if (articles.isEmpty()) LookupResult.NothingFound else LookupResult.Found(articles)
    }

    private suspend fun get(address: String): String? = suspendCancellableCoroutine { waiting ->
        val connection = URL(address).openConnection() as HttpsURLConnection
        // Closing the connection is what ends a read that is stuck.
        waiting.invokeOnCancellation { connection.disconnect() }
        try {
            waiting.resume(read(connection))
        } catch (e: IOException) {
            waiting.resumeWithException(e)
        }
    }

    private fun read(connection: HttpsURLConnection): String? =
        try {
            connection.connectTimeout = CONNECT_MS
            connection.readTimeout = READ_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", "LifePilot/1.0 (Android app)")
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) null else connection.inputStream.use { input ->
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    bytes.write(buffer, 0, n)
                    if (bytes.size() > MAX_BYTES) throw IOException("Answer too long")
                }
                bytes.toString("UTF-8")
            }
        } finally {
            connection.disconnect()
        }

    internal companion object {
        const val CONNECT_MS = 5_000
        const val READ_MS = 6_000
        const val TOTAL_MS = 9_000L
        const val MAX_BYTES = 400_000

        fun address(query: String, sinhala: Boolean): String =
            "https://${if (sinhala) "si" else "en"}.wikipedia.org/w/api.php?action=query&generator=search&gsrlimit=5" +
                "&gsrsearch=${URLEncoder.encode(query, "UTF-8")}" +
                "&prop=extracts%7Cinfo%7Cpageprops&ppprop=disambiguation&exintro=1&explaintext=1&exlimit=5&inprop=url" +
                "&format=json&formatversion=2"
    }
}

/** Reads Wikipedia's answer. */
internal object WikipediaAnswer {
    /** The articles, best first; empty when nothing matched, null when the answer is not usable. */
    fun parse(body: String): List<WebArticle>? = try {
        val root = Json.parseToJsonElement(body).jsonObject
        if ("error" in root) {
            null
        } else {
            root["query"]?.jsonObject?.get("pages")?.jsonArray.orEmpty()
                .map { it.jsonObject }
                // "Python may refer to: …" pages only list other pages.
                .filter { "pageprops" !in it }
                .sortedBy { it["index"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE }
                .mapNotNull { page ->
                    val title = page["title"]?.jsonPrimitive?.contentOrNull
                    val text = page["extract"]?.jsonPrimitive?.contentOrNull?.trim()
                    val url = page["fullurl"]?.jsonPrimitive?.contentOrNull
                    if (title.isNullOrBlank() || text.isNullOrBlank() || url.isNullOrBlank()) null else WebArticle(title, text, url)
                }
        }
    } catch (_: IllegalArgumentException) { // not JSON, or not the expected shape
        null
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WebModule {
    @Binds
    abstract fun bindOnlineLookup(impl: WikipediaLookup): OnlineLookup
}
