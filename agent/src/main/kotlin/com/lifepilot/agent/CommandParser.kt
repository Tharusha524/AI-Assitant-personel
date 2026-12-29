package com.lifepilot.agent

import com.lifepilot.agent.phone.PhoneCommands

/**
 * Recognises clear, common commands with plain rules, in English, Singlish and Sinhala.
 * These need no language model, so they are instant and work before any model is set up.
 * Anything not clearly matched returns null and goes to the model.
 */
object CommandParser {

    private val ignoreCase = setOf(RegexOption.IGNORE_CASE)

    // ---- Reminders and tasks
    private val remindStart = Regex("^\\s*(?:please\\s+|pls\\s+)?(?:can you\\s+)?remind\\s+me\\s+(?:to\\s+|about\\s+|that\\s+)?", ignoreCase)
    private val reminderStart = Regex("^\\s*(?:please\\s+)?(?:set|create|add|make)\\s+(?:a\\s+|an\\s+)?reminder\\s*(?:for\\s+|to\\s+|about\\s+|:)?\\s*", ignoreCase)
    private val taskStart = Regex("^\\s*(?:please\\s+)?(?:add|create|new|make)\\s+(?:a\\s+)?(?:new\\s+)?(?:task|to-?do)\\s*(?:to\\s+|for\\s+|:)?\\s*", ignoreCase)

    // Singlish: "... mathak karanna", "mata ... mathak karanna", "task ekak danna"
    private val singlishRemind = Regex("\\b(?:mata\\s+)?(?:mathak|matak|mathaka)\\s+(?:karanna|krnna|karapan|karanne|karannako|karanawada)\\b", ignoreCase)
    private val singlishTask = Regex("\\b(?:task|wade|wadak)\\s+(?:ekak\\s+)?(?:danna|dannako|hadanna|add\\s+karanna)\\b", ignoreCase)

    // Sinhala: "මට ... මතක් කරන්න"
    private val sinhalaRemind = Regex("මතක්\\s*(?:කරන්න|කරන්නෙ|කරන්නේ|කරලා|කරන්නකො|කරන්නකෝ)")
    private val sinhalaTask = Regex("(?:කාර්යයක්|වැඩක්)\\s*(?:එකතු\\s*කරන්න|දාන්න|හදන්න)")
    private val sinhalaFiller = Regex("(?:^|\\s)(?:මට|මගේ)(?=\\s|$)")
    private val singlishFiller = Regex("\\b(?:mata|please|pls)\\b", ignoreCase)

    // A question like "remind me what X is" is not a reminder.
    private val questionAfterRemind = Regex("^\\s*(?:what|how|why|who|which|when|where)\\b", ignoreCase)

    // ---- Listing tasks
    private val listEnglish = Regex(
        "\\b(?:what(?:'s| is| are)?|show(?: me)?|list|read|tell me)\\b.*\\b(?:tasks?|to-?dos?|agenda|plan|schedule|to do)\\b" +
            "|\\bwhat do i (?:have|need) to do\\b|\\bmy (?:tasks?|to-?dos?|agenda)\\b",
        ignoreCase,
    )
    private val listSinglish = Regex("\\b(?:wada|weda|tasks?)\\s+(?:monawada|mokakda|monawa|pennanna|kiyanna)\\b|\\bmage\\s+(?:wada|weda|tasks?)\\b", ignoreCase)
    private val listSinhala = Regex("වැඩ\\s*(?:මොනවාද|මොනවද|පෙන්වන්න|කියන්න)|මගේ\\s*වැඩ|කාර්යයන්")

    // ---- Notes, memory, completion, focus
    private val noteStart = Regex("^\\s*(?:please\\s+)?(?:(?:take|make|save|add|write|create)\\s+(?:a\\s+)?note\\s*(?:that|:|-)?|note(?:\\s+down)?\\s*:|jot down|write down)\\s*", ignoreCase)
    private val rememberStart = Regex("^\\s*(?:please\\s+)?remember\\s+(?:that\\s+)?", ignoreCase)
    private val sinhalaRemember = Regex("මතක\\s*(?:තබා\\s*ගන්න|තියාගන්න|තියා\\s*ගන්න)")
    private val singlishRemember = Regex("\\bmathaka\\s+(?:thiyaganna|thiyagannako|tiyaganna)\\b", ignoreCase)
    // Only clear "mark done" wording; "finish the report by Friday" is a new task, not this.
    private val completeStart = Regex(
        "^\\s*(?:please\\s+)?(?:(?:mark|tick(?:\\s+off)?|check\\s+off)\\s+(?:the\\s+)?(?:task\\s+)?|(?:complete|finish)\\s+(?:the\\s+)?task\\s+)(.+?)(?:\\s+as\\s+(?:done|complete|completed|finished))?\\s*[.!]?$",
        ignoreCase,
    )
    private val doneSuffix = Regex("^\\s*(?:i\\s+(?:have\\s+|just\\s+)?(?:finished|completed|did)|i'?m\\s+done\\s+with|done\\s+with)\\s+(?:the\\s+)?(?:task\\s+)?(.+?)\\s*[.!]?$", ignoreCase)
    private val focusStart = Regex("^\\s*(?:please\\s+)?(?:start|begin|run)\\s+(?:a\\s+)?(?:focus|pomodoro)(?:\\s+(?:timer|session))?(?:\\s+(?:for\\s+)?(\\d{1,3})\\s*(?:min|mins|minutes?))?\\s*[.!]?$", ignoreCase)

    // ---- Week summary: "how was my week", "weekly report", "sathiya kohomada", "සතිය කොහොමද"
    private val weekEnglish = Regex(
        "\\bhow\\s+(?:was|is|did|has)\\s+(?:my\\s+)?(?:last\\s+|this\\s+|the\\s+)?week\\b" +
            "|\\bhow\\s+did\\s+i\\s+do\\s+(?:this|last)\\s+week\\b" +
            "|\\b(?:weekly|week'?s?)\\s+(?:report|summary|review|stats)\\b" +
            "|\\bsummar(?:y|i[sz]e)\\s+(?:of\\s+)?my\\s+(?:last\\s+|this\\s+)?week\\b",
        ignoreCase,
    )
    private val weekSinglish = Regex("\\b(?:mage\\s+|giya\\s+|me\\s+)?(?:sathiya|sathiye)\\s+(?:kohomada|kohomeda|report|summary)\\b", ignoreCase)
    private val weekSinhala = Regex("සතිය\\s*(?:කොහොමද|කෙසේද)|සතියේ\\s*(?:වාර්තාව|සාරාංශය)")
    private val lastWeekWords = Regex("\\b(?:last\\s+week|giya\\s+sathiy[ae])\\b", ignoreCase)

    fun parse(text: String): AgentAction? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        // Reminders first: they are the most common command.
        remindStart.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1)
            if (questionAfterRemind.containsMatchIn(rest)) return null
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = true)
        }
        reminderStart.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1)
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = true)
        }
        if (singlishRemind.containsMatchIn(trimmed)) {
            val rest = trimmed.replace(singlishRemind, " ").replace(singlishFiller, " ")
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = true)
        }
        if (sinhalaRemind.containsMatchIn(trimmed)) {
            val rest = trimmed.replace(sinhalaRemind, " ").replace(sinhalaFiller, " ")
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = true)
        }
        taskStart.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1)
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = false)
        }
        if (singlishTask.containsMatchIn(trimmed)) {
            val rest = trimmed.replace(singlishTask, " ").replace(singlishFiller, " ")
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = false)
        }
        if (sinhalaTask.containsMatchIn(trimmed)) {
            val rest = trimmed.replace(sinhalaTask, " ").replace(sinhalaFiller, " ")
            return AgentAction.CreateTask(title = rest, whenText = rest, remind = false)
        }

        noteStart.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1).trim()
            if (rest.isNotEmpty()) return AgentAction.CreateNote(rest)
        }
        rememberStart.find(trimmed)?.let { m ->
            val rest = trimmed.substring(m.range.last + 1).trim()
            if (rest.isNotEmpty() && !questionAfterRemind.containsMatchIn(rest)) return AgentAction.Remember(rest)
        }
        if (sinhalaRemember.containsMatchIn(trimmed)) {
            val rest = trimmed.replace(sinhalaRemember, " ").trim()
            if (rest.isNotEmpty()) return AgentAction.Remember(rest)
        }
        if (singlishRemember.containsMatchIn(trimmed)) {
            val rest = trimmed.replace(singlishRemember, " ").trim()
            if (rest.isNotEmpty()) return AgentAction.Remember(rest)
        }

        focusStart.find(trimmed)?.let { m ->
            val minutes = m.groupValues[1].toIntOrNull() ?: DEFAULT_FOCUS_MINUTES
            return AgentAction.StartFocus(minutes)
        }
        completeStart.find(trimmed)?.let { m -> return AgentAction.CompleteTask(m.groupValues[1]) }
        doneSuffix.find(trimmed)?.let { m -> return AgentAction.CompleteTask(m.groupValues[1]) }

        PhoneCommands.parseWebSearch(trimmed)?.let { return AgentAction.Phone(it) }
        PhoneCommands.parse(trimmed)?.let { return AgentAction.Phone(it) }

        if (weekEnglish.containsMatchIn(trimmed) || weekSinglish.containsMatchIn(trimmed) || weekSinhala.containsMatchIn(trimmed)) {
            return AgentAction.WeekSummary(lastWeek = lastWeekWords.containsMatchIn(trimmed) || "පසුගිය" in trimmed)
        }
        if (listEnglish.containsMatchIn(trimmed) || listSinglish.containsMatchIn(trimmed) || listSinhala.containsMatchIn(trimmed)) {
            return AgentAction.ListTasks(rangeOf(trimmed))
        }
        // Last, so "open my tasks" shows LifePilot's tasks.
        PhoneCommands.parseOpenApp(trimmed)?.let { return AgentAction.Phone(it) }
        return PhoneCommands.guess(trimmed)?.let { AgentAction.GuessedPhone(it) }
    }

    internal fun rangeOf(text: String): TaskRange {
        val t = text.lowercase()
        return when {
            Regex("\\b(?:overdue|late|missed|parakku)\\b").containsMatchIn(t) || "පරක්කු" in t -> TaskRange.OVERDUE
            Regex("\\b(?:tomorrow|tmrw|heta)\\b").containsMatchIn(t) || "හෙට" in t -> TaskRange.TOMORROW
            Regex("\\b(?:week|sathiye|sathiya)\\b").containsMatchIn(t) || "සතියේ" in t || "සතිය" in t -> TaskRange.WEEK
            Regex("\\b(?:all|every|okkoma)\\b").containsMatchIn(t) || "ඔක්කොම" in t -> TaskRange.ALL
            else -> TaskRange.TODAY
        }
    }

    const val DEFAULT_FOCUS_MINUTES = 25
}
