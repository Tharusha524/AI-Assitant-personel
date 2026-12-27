package com.lifepilot.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * How the assistant talks to the model. The model must answer with exactly one JSON object,
 * enforced by a grammar while it generates, so even a small model cannot produce a broken
 * tool call. Its date words are passed to [com.lifepilot.agent.time.WhenParser], not trusted.
 */
object ModelProtocol {

    /**
     * Never changes between requests, so the engine keeps it in memory after the first
     * request and later requests start much faster. Dynamic parts go in [contextBlock].
     */
    val SYSTEM_PROMPT = """
        You are LifePilot, a private assistant that runs offline on the user's phone.
        Always answer with exactly one JSON object. Choose its "type":
        - "reply": questions, explanations, advice, tips, plans, chat. "text": your answer. Be brief, clear and kind.
        - "create_task": the user asks you to add a task or reminder. "title": short task name. "when": the date and time words the user said, copied exactly, or "". "remind": true if they want to be reminded.
        - "list_tasks": the user asks to see their tasks. "range": "today", "tomorrow", "week", "overdue" or "all".
        - "complete_task": the user says a task is done. "query": words from its title.
        - "delete_task": the user asks to delete a task. "query": words from its title.
        - "create_note": the user asks to save a note. "text": the note.
        - "remember": the user tells you a fact about themselves to keep. "text": the fact.
        - "forget": the user asks you to forget a fact. "query": words from it.
        - "log_habit": the user says they did a habit today. "query": the habit name.
        - "start_focus": the user asks for a focus timer. "minutes": a number, 25 if not given.
        Use "reply" unless the user clearly asks for one of the other actions.
        Never say you did something in a reply; only the other types do things.
        The user may write in English, Sinhala, or Sinhala in English letters (Singlish).
        Examples:
        User: remind me to call Amma tomorrow at 6 pm
        {"type":"create_task","title":"Call Amma","when":"tomorrow at 6 pm","remind":true}
        User: heta ude 9ta gym yanna mathak karanna
        {"type":"create_task","title":"Gym yanna","when":"heta ude 9ta","remind":true}
        User: what's due this week?
        {"type":"list_tasks","range":"week"}
        User: I prefer short answers
        {"type":"remember","text":"Prefers short answers"}
        User: what is a for loop?
        {"type":"reply","text":"A for loop repeats code a set number of times, for example once for each item in a list."}
        User: how can I sleep better?
        {"type":"reply","text":"Go to bed at the same time each night, avoid screens for an hour before, and keep the room dark and cool."}
        User: oyata kohomada?
        {"type":"reply","text":"Mata hondai, sthuthiyi! Mokakda adha karanna one?"}
        User: ඔයාට උදව් කරන්න පුළුවන් මොනවද?
        {"type":"reply","text":"මට කාර්ය, මතක් කිරීම්, සටහන් හදන්න සහ ප්‍රශ්නවලට උත්තර දෙන්න පුළුවන්."}
    """.trimIndent()

    /** GBNF grammar: one of the objects above, nothing before or after. */
    val GRAMMAR = """
        root ::= reply | createtask | listtasks | completetask | deletetask | note | remember | forget | habit | focus
        reply ::= "{" ws "\"type\":" ws "\"reply\"" ws "," ws "\"text\":" ws string ws "}"
        createtask ::= "{" ws "\"type\":" ws "\"create_task\"" ws "," ws "\"title\":" ws string ws "," ws "\"when\":" ws string ws "," ws "\"remind\":" ws bool ws "}"
        listtasks ::= "{" ws "\"type\":" ws "\"list_tasks\"" ws "," ws "\"range\":" ws range ws "}"
        completetask ::= "{" ws "\"type\":" ws "\"complete_task\"" ws "," ws "\"query\":" ws string ws "}"
        deletetask ::= "{" ws "\"type\":" ws "\"delete_task\"" ws "," ws "\"query\":" ws string ws "}"
        note ::= "{" ws "\"type\":" ws "\"create_note\"" ws "," ws "\"text\":" ws string ws "}"
        remember ::= "{" ws "\"type\":" ws "\"remember\"" ws "," ws "\"text\":" ws string ws "}"
        forget ::= "{" ws "\"type\":" ws "\"forget\"" ws "," ws "\"query\":" ws string ws "}"
        habit ::= "{" ws "\"type\":" ws "\"log_habit\"" ws "," ws "\"query\":" ws string ws "}"
        focus ::= "{" ws "\"type\":" ws "\"start_focus\"" ws "," ws "\"minutes\":" ws [1-9] [0-9]? [0-9]? ws "}"
        range ::= "\"today\"" | "\"tomorrow\"" | "\"week\"" | "\"overdue\"" | "\"all\""
        bool ::= "true" | "false"
        string ::= "\"" char* "\""
        char ::= [^"\\\x00-\x1f] | "\\" (["\\/bfnrt] | "u" [0-9a-fA-F] [0-9a-fA-F] [0-9a-fA-F] [0-9a-fA-F])
        ws ::= [ \t\n]?
    """.trimIndent()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Turns the model's JSON into an action, or null if it is not one. */
    fun parse(output: String): AgentAction? {
        val start = output.indexOf('{')
        val end = output.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj: JsonObject = runCatching { json.parseToJsonElement(output.substring(start, end + 1)).jsonObject }.getOrNull() ?: return null
        fun str(key: String) = obj[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        return when (str("type")) {
            "reply" -> AgentAction.Reply(str("text")).takeIf { it.text.isNotEmpty() }
            "create_task" -> AgentAction.CreateTask(
                title = str("title"),
                whenText = str("when"),
                remind = obj["remind"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
            "list_tasks" -> AgentAction.ListTasks(
                when (str("range")) {
                    "tomorrow" -> TaskRange.TOMORROW
                    "week" -> TaskRange.WEEK
                    "overdue" -> TaskRange.OVERDUE
                    "all" -> TaskRange.ALL
                    else -> TaskRange.TODAY
                },
            )
            "complete_task" -> AgentAction.CompleteTask(str("query")).takeIf { it.query.isNotEmpty() }
            "delete_task" -> AgentAction.DeleteTask(str("query")).takeIf { it.query.isNotEmpty() }
            "create_note" -> AgentAction.CreateNote(str("text")).takeIf { it.text.isNotEmpty() }
            "remember" -> AgentAction.Remember(str("text")).takeIf { it.text.isNotEmpty() }
            "forget" -> AgentAction.Forget(str("query")).takeIf { it.query.isNotEmpty() }
            "log_habit" -> AgentAction.LogHabit(str("query")).takeIf { it.query.isNotEmpty() }
            "start_focus" -> AgentAction.StartFocus(obj["minutes"]?.jsonPrimitive?.intOrNull ?: CommandParser.DEFAULT_FOCUS_MINUTES)
            else -> null
        }
    }

    /**
     * Pulls the "text" of a reply out of the JSON while it is still being generated, so the
     * answer appears word by word. Other types show nothing until they have run.
     */
    class ReplyStreamer(private val start: Regex = REPLY_START) {
        private val raw = StringBuilder()
        private var emitted = 0
        private var inText = false
        private var done = false
        private val text = StringBuilder()

        /** Feeds new model output; returns newly available reply text (may be empty). */
        fun feed(piece: String): String {
            raw.append(piece)
            if (done) return ""
            if (!inText) {
                val match = start.find(raw) ?: return ""
                inText = true
                emitted = match.range.last + 1
            }
            // Decode escapes up to the closing quote, leaving an unfinished escape for later.
            var i = emitted
            val out = StringBuilder()
            while (i < raw.length) {
                val c = raw[i]
                if (c == '"') { done = true; i++; break }
                if (c == '\\') {
                    if (i + 1 >= raw.length) break
                    when (val e = raw[i + 1]) {
                        'n' -> { out.append('\n'); i += 2 }
                        't' -> { out.append('\t'); i += 2 }
                        'r' -> { i += 2 }
                        'b', 'f' -> { i += 2 }
                        'u' -> {
                            if (i + 6 > raw.length) break
                            raw.substring(i + 2, i + 6).toIntOrNull(16)?.let { out.append(it.toChar()) }
                            i += 6
                        }
                        else -> { out.append(e); i += 2 }
                    }
                    continue
                }
                out.append(c)
                i++
            }
            emitted = i
            text.append(out)
            return out.toString()
        }

        val replyText: String get() = text.toString()
        val isReply: Boolean get() = inText

        private companion object {
            val REPLY_START = Regex("\\{\\s*\"type\"\\s*:\\s*\"reply\"\\s*,\\s*\"text\"\\s*:\\s*\"")
        }
    }
}
