package com.lifepilot.agent.knowledge

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random

data class QuizQuestion(val question: String, val options: List<String>, val answer: Int)

data class Flashcard(val front: String, val back: String)

/**
 * The shapes study answers must have. A grammar makes the model write exactly [count] items in
 * valid JSON; the parser still checks every item, and keeps the finished ones if the model was
 * cut off by the length limit.
 */
object StudyFormats {
    private const val STRING = "string ::= \"\\\"\" char* \"\\\"\"\n" +
        "char ::= [^\"\\\\\\x00-\\x1f] | \"\\\\\" ([\"\\\\/bfnrt] | \"u\" [0-9a-fA-F] [0-9a-fA-F] [0-9a-fA-F] [0-9a-fA-F])\n" +
        "ws ::= [ \\t\\n]?"

    private fun list(key: String, item: String, count: Int): String {
        val items = List(count) { "item" }.joinToString(" ws \",\" ws ")
        return "root ::= \"{\" ws \"\\\"$key\\\":\" ws \"[\" ws $items ws \"]\" ws \"}\"\n" +
            "item ::= $item\n$STRING"
    }

    fun quizGrammar(count: Int) = list(
        "questions",
        "\"{\" ws \"\\\"q\\\":\" ws string ws \",\" ws \"\\\"options\\\":\" ws \"[\" ws string ws \",\" ws string ws \",\" ws string ws \",\" ws string ws \"]\" ws \",\" ws \"\\\"answer\\\":\" ws [0-3] ws \"}\"",
        count,
    )

    fun flashcardGrammar(count: Int) = list(
        "cards",
        "\"{\" ws \"\\\"front\\\":\" ws string ws \",\" ws \"\\\"back\\\":\" ws string ws \"}\"",
        count,
    )

    fun topicsGrammar(count: Int) = list("topics", "string", count)

    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** Valid questions only, with the options shuffled so the right one is not always first. */
    fun parseQuiz(raw: String, random: Random = Random.Default): List<QuizQuestion> = items(raw, "questions").mapNotNull { obj ->
        val o = obj as? JsonObject ?: return@mapNotNull null
        val q = o.str("q")
        val options = (o["options"] as? JsonArray)?.map { withoutLetter(it.jsonPrimitive.contentOrNull?.trim().orEmpty()) }.orEmpty()
        val answer = o["answer"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
        val usable = q.isNotEmpty() && options.size == 4 && answer in options.indices &&
            options.all { it.isNotEmpty() } && options.map { it.lowercase() }.distinct().size == 4
        if (!usable) return@mapNotNull null
        // "All of the above" only makes sense in the order written, so those stay unshuffled.
        val order = if (options.any { ORDERED.containsMatchIn(it) }) options.indices.toList() else options.indices.shuffled(random)
        QuizQuestion(q, order.map { options[it] }, order.indexOf(answer))
    }.distinctBy { it.question.lowercase() }

    /** "a. Light", "B) Light", "(c) Light", "1. Light" -> "Light": the labels would be wrong after shuffling. */
    internal fun withoutLetter(option: String): String = option.replace(Regex("^\\(?[a-dA-D1-4][.):]\\s+"), "").trim()

    private val ORDERED = Regex("(?i)\\b(all|none|both) of the above\\b|\\babove\\b")

    fun parseFlashcards(raw: String): List<Flashcard> = items(raw, "cards").mapNotNull { obj ->
        val o = obj as? JsonObject ?: return@mapNotNull null
        Flashcard(o.str("front"), o.str("back")).takeIf { it.front.isNotEmpty() && it.back.isNotEmpty() && !it.front.equals(it.back, ignoreCase = true) }
    }.distinctBy { it.front.lowercase() }

    fun parseTopics(raw: String): List<String> = items(raw, "topics")
        .mapNotNull { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()?.trim()?.trimEnd('.') }
        .filter { it.isNotEmpty() && it.length <= 80 }
        .distinctBy { it.lowercase() }

    /** Finished items so far, for "2 of 4 ready" while the model writes. */
    fun finishedCount(raw: String, key: String): Int = runCatching { items(raw, key).size }.getOrDefault(0)

    /** The array under [key]; if the JSON was cut off, the items that were finished. */
    private fun items(raw: String, key: String): List<kotlinx.serialization.json.JsonElement> {
        runCatching { json.parseToJsonElement(raw.substring(raw.indexOf('{'))).jsonObject[key]?.jsonArray }.getOrNull()?.let { return it }
        val start = raw.indexOf('[', raw.indexOf("\"$key\"").takeIf { it >= 0 } ?: return emptyList())
        if (start < 0) return emptyList()
        return completeElements(raw, start + 1).mapNotNull { runCatching { json.parseToJsonElement(it) }.getOrNull() }
    }

    /** Top-level objects and strings of an array that starts before [from], up to where it was cut. */
    internal fun completeElements(raw: String, from: Int): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inString = false
        var escaped = false
        var begin = -1
        for (i in from until raw.length) {
            val c = raw[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> {
                        inString = false
                        if (depth == 0) out += raw.substring(begin, i + 1)
                    }
                }
                continue
            }
            when (c) {
                '"' -> { inString = true; if (depth == 0) begin = i }
                '{', '[' -> { if (depth == 0) begin = i; depth++ }
                '}', ']' -> {
                    if (depth == 0) return out // the end of the array itself
                    depth--
                    if (depth == 0) out += raw.substring(begin, i + 1)
                }
            }
        }
        return out
    }

    private fun JsonObject.str(key: String) = this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }?.trim().orEmpty()
}
