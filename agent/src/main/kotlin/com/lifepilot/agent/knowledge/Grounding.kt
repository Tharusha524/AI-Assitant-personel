package com.lifepilot.agent.knowledge

import com.lifepilot.agent.ModelProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Answers from the user's files must come from the files. Small models still invent facts when
 * the answer is not there, so two checks are made: the model must first say whether the
 * sources answer the question at all, and names and numbers in its answer must appear in the
 * sources. An answer that fails either is reported as "not found", never shown as fact.
 */
object Grounding {
    /** "found" comes first, so a "no" ends the answer at once. */
    val GRAMMAR = """
        root ::= "{" ws "\"found\":" ws ( "true" ws "," ws "\"answer\":" ws string | "false" ) ws "}"
        string ::= "\"" char* "\""
        char ::= [^"\\\x00-\x1f] | "\\" (["\\/bfnrt] | "u" [0-9a-fA-F] [0-9a-fA-F] [0-9a-fA-F] [0-9a-fA-F])
        ws ::= [ \t\n]?
    """.trimIndent()

    /** Shows the answer text while the model writes it. */
    fun streamer() = ModelProtocol.ReplyStreamer(Regex("\\{\\s*\"found\"\\s*:\\s*true\\s*,\\s*\"answer\"\\s*:\\s*\""))

    private val json = Json { isLenient = true }

    /** The answer, or null if the model said the sources do not have it (or wrote nothing usable). */
    fun parse(raw: String): String? {
        val obj = runCatching { json.parseToJsonElement(raw.substring(raw.indexOf('{'))).jsonObject }.getOrNull() ?: return null
        if (obj["found"]?.jsonPrimitive?.booleanOrNull != true) return null
        return obj["answer"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * True when the answer names things the sources never mention: any number of two or more
     * digits, or two or more capitalised words (not starting a sentence) that are not in
     * [support]. Sinhala has no capitals, so there only numbers are checked.
     */
    fun unsupported(answer: String, support: String): Boolean {
        val known = support.lowercase()
        val text = answer.replace(Regex("\\[\\d{1,2}]"), " ").plainText()
        val numbers = Regex("\\d[\\d.,:]*\\d").findAll(text).map { it.value }.filter { it !in known }
        if (numbers.any()) return true
        val names = text.split(Regex("(?<=[.!?:])\\s+|\\n+")).flatMap { sentence ->
            sentence.split(Regex("[^\\p{L}\\p{N}'-]+")).filter { it.isNotEmpty() }.drop(1)
        }.filter { it.length >= 3 && it[0].isUpperCase() && it.lowercase() !in IGNORED && it.lowercase() !in known }
        return names.distinct().size >= 2
    }

    private val IGNORED = setOf("source", "sources", "document", "documents", "page", "note", "notes", "memory", "however", "also")
}

/** Removes Markdown marks small models like to add: bold, headings, "* " bullets become "- ". */
fun String.plainText(): String = this
    .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
    .replace(Regex("__(.+?)__"), "$1")
    .replace(Regex("(?m)^#{1,6}\\s+"), "")
    .replace(Regex("(?m)^(\\s*)[*•]\\s+"), "$1- ")
