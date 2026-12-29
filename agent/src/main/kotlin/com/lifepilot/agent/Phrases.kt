package com.lifepilot.agent

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The assistant's own sentences after an action, in the user's language. Written by hand
 * rather than by the model, so a confirmation always says exactly what was done.
 */
internal interface Phrases {
    fun taskAdded(title: String, whenText: String?, reminder: Boolean): String
    fun guessedPm(time: String): String
    fun timePassed(whenText: String): String
    fun noTitle(): String
    fun tasksHeader(range: TaskRange, count: Int): String
    fun noTasks(range: TaskRange): String
    fun moreTasks(count: Int): String
    fun completed(title: String, next: Boolean): String
    fun notFound(query: String): String
    fun whichOne(options: List<String>): String
    fun confirmDeleteTask(title: String): String
    fun deletedTask(title: String): String
    fun noteSaved(): String
    fun remembered(text: String): String
    fun confirmForget(text: String): String
    fun forgot(text: String): String
    fun noMemory(query: String): String
    fun habitDone(title: String): String
    fun habitAlreadyDone(title: String): String
    fun focusStarted(minutes: Int): String
    fun cancelled(): String
    fun failed(): String
    fun noModel(): String
    fun overdue(): String
    fun weekSummary(lastWeek: Boolean, tasks: Int, tasksBefore: Int, focusMinutes: Long, habitsPercent: Int?): String
    fun quietWeek(lastWeek: Boolean): String
    fun notInFiles(): String
    fun fromSources(names: String): String
    fun fromWikipedia(titles: String): String
    /** After an answer the model gave alone because Wikipedia could not be reached. */
    fun notCheckedOnline(): String
    fun seeDoctor(): String
    fun askGoogle(): String
    fun lookupIsOff(): String
    fun wikipediaUnreachable(): String
    /** Starts with "⚠" so the chat shows it as a warning. */
    fun dangerous(commands: String): String

    fun day(date: LocalDate, today: LocalDate): String
    fun time(time: LocalTime): String
    fun at(date: LocalDate, time: LocalTime?, today: LocalDate): String

    companion object {
        fun of(language: InputLanguage): Phrases = when (language) {
            InputLanguage.ENGLISH -> EnglishPhrases
            InputLanguage.SINHALA -> SinhalaPhrases
            InputLanguage.SINGLISH -> SinglishPhrases
        }
    }
}

private object EnglishPhrases : Phrases {
    override fun taskAdded(title: String, whenText: String?, reminder: Boolean) = buildString {
        append("Done. I added \"$title\"")
        if (whenText != null) append(" for $whenText")
        if (reminder) append(", with a reminder")
        append('.')
    }
    override fun guessedPm(time: String) = "I took that as $time. Tell me if you meant a different time."
    override fun timePassed(whenText: String) = "$whenText has already passed. When should it be instead?"
    override fun noTitle() = "What should the task say?"
    override fun tasksHeader(range: TaskRange, count: Int) = when (range) {
        TaskRange.TODAY -> "Today you have $count ${plural(count)}:"
        TaskRange.TOMORROW -> "Tomorrow you have $count ${plural(count)}:"
        TaskRange.WEEK -> "This week you have $count ${plural(count)}:"
        TaskRange.OVERDUE -> "You have $count overdue ${plural(count)}:"
        TaskRange.ALL -> "You have $count open ${plural(count)}:"
    }
    private fun plural(n: Int) = if (n == 1) "task" else "tasks"
    override fun noTasks(range: TaskRange) = when (range) {
        TaskRange.TODAY -> "Nothing is due today."
        TaskRange.TOMORROW -> "Nothing is due tomorrow."
        TaskRange.WEEK -> "Nothing is due this week."
        TaskRange.OVERDUE -> "Nothing is overdue."
        TaskRange.ALL -> "You have no open tasks."
    }
    override fun moreTasks(count: Int) = "…and $count more in Tasks."
    override fun completed(title: String, next: Boolean) =
        "Marked \"$title\" as done." + if (next) " The next one in the series is added." else ""
    override fun notFound(query: String) = "I couldn't find \"$query\"."
    override fun whichOne(options: List<String>) = "Which one do you mean? " + options.joinToString("; ") { "\"$it\"" }
    override fun confirmDeleteTask(title: String) = "Delete the task \"$title\"? This can't be undone."
    override fun deletedTask(title: String) = "Deleted \"$title\"."
    override fun noteSaved() = "Saved to Notes."
    override fun remembered(text: String) = "I'll remember that: \"$text\". You can see or delete it in More > AI memory."
    override fun confirmForget(text: String) = "Forget \"$text\"?"
    override fun forgot(text: String) = "Forgotten: \"$text\"."
    override fun noMemory(query: String) = "I don't have anything saved about \"$query\"."
    override fun habitDone(title: String) = "Marked \"$title\" as done today."
    override fun habitAlreadyDone(title: String) = "\"$title\" was already done today."
    override fun focusStarted(minutes: Int) = "Started a $minutes-minute focus timer."
    override fun notInFiles() = "I couldn't find anything about that in your notes, memory or documents."
    override fun fromSources(names: String) = "From: $names"
    override fun fromWikipedia(titles: String) = "From Wikipedia: $titles"
    override fun notCheckedOnline() = "I could not reach the internet, so this is from my own memory and may be wrong."
    override fun seeDoctor() = "This is general information. For your own health, please see a doctor."
    override fun askGoogle() = "I looked in Wikipedia but found no clear answer. Shall I search Google in your browser?"
    override fun lookupIsOff() = "Looking things up online is off. You can turn it on in More > AI models."
    override fun wikipediaUnreachable() = "I could not reach Wikipedia. Check the internet connection and try again."
    override fun dangerous(commands: String) = "⚠ Careful: $commands can delete your work. Check before running it."
    override fun cancelled() = "OK, I didn't change anything."
    override fun failed() = "Sorry, that didn't work. Nothing was changed."
    override fun noModel() =
        "I can do simple commands like \"remind me to call Amma tomorrow at 6 pm\" or \"what are my tasks today\". " +
            "For questions and conversation, add an AI model in More > AI models."
    override fun overdue() = "overdue"
    override fun weekSummary(lastWeek: Boolean, tasks: Int, tasksBefore: Int, focusMinutes: Long, habitsPercent: Int?) = buildString {
        append(if (lastWeek) "Last week" else "This week so far").append(": ")
        append("$tasks ${plural(tasks)} done")
        if (tasksBefore > 0) append(" ($tasksBefore the week before)")
        if (focusMinutes > 0) append(", ${hoursMinutes(focusMinutes, "h", "min")} of focus")
        if (habitsPercent != null) append(", habits $habitsPercent% done")
        append(". See More > Insights for the details.")
    }
    override fun quietWeek(lastWeek: Boolean) =
        if (lastWeek) "Nothing was recorded last week." else "Nothing is recorded this week yet."

    override fun day(date: LocalDate, today: LocalDate) = when (date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
    }
    override fun time(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    override fun at(date: LocalDate, time: LocalTime?, today: LocalDate) =
        day(date, today) + (time?.let { " at " + time(it) } ?: "")
}

private object SinhalaPhrases : Phrases {
    override fun taskAdded(title: String, whenText: String?, reminder: Boolean) = buildString {
        append("හරි. \"$title\" එකතු කළා")
        if (whenText != null) append(" ($whenText)")
        if (reminder) append(", මතක් කිරීමක් සමඟ")
        append('.')
    }
    override fun guessedPm(time: String) = "මම එය $time ලෙස ගත්තා. වෙනත් වේලාවක් නම් කියන්න."
    override fun timePassed(whenText: String) = "$whenText දැනටමත් ගෙවිලා. ඒ වෙනුවට කවදාද?"
    override fun noTitle() = "කාර්යයේ නම කුමක්ද?"
    override fun tasksHeader(range: TaskRange, count: Int) = when (range) {
        TaskRange.TODAY -> "අද කාර්යයන් $count ක් තිබෙනවා:"
        TaskRange.TOMORROW -> "හෙට කාර්යයන් $count ක් තිබෙනවා:"
        TaskRange.WEEK -> "මේ සතියේ කාර්යයන් $count ක් තිබෙනවා:"
        TaskRange.OVERDUE -> "කල් ඉකුත් වූ කාර්යයන් $count ක් තිබෙනවා:"
        TaskRange.ALL -> "විවෘත කාර්යයන් $count ක් තිබෙනවා:"
    }
    override fun noTasks(range: TaskRange) = when (range) {
        TaskRange.TODAY -> "අදට කිසිම කාර්යයක් නැහැ."
        TaskRange.TOMORROW -> "හෙටට කිසිම කාර්යයක් නැහැ."
        TaskRange.WEEK -> "මේ සතියට කිසිම කාර්යයක් නැහැ."
        TaskRange.OVERDUE -> "කල් ඉකුත් වූ කාර්යයන් නැහැ."
        TaskRange.ALL -> "විවෘත කාර්යයන් නැහැ."
    }
    override fun moreTasks(count: Int) = "…තවත් $count ක් Tasks හි ඇත."
    override fun completed(title: String, next: Boolean) =
        "\"$title\" අවසන් කළා." + if (next) " ඊළඟ එක එකතු කළා." else ""
    override fun notFound(query: String) = "\"$query\" හමු වුණේ නැහැ."
    override fun whichOne(options: List<String>) = "කුමන එකද? " + options.joinToString("; ") { "\"$it\"" }
    override fun confirmDeleteTask(title: String) = "\"$title\" කාර්යය මකන්නද? මෙය ආපසු ගත නොහැක."
    override fun deletedTask(title: String) = "\"$title\" මැකුවා."
    override fun noteSaved() = "සටහන් වලට සුරැකුවා."
    override fun remembered(text: String) = "මතක තබා ගන්නම්: \"$text\". More > AI memory හි බලන්න හෝ මකන්න පුළුවන්."
    override fun confirmForget(text: String) = "\"$text\" අමතක කරන්නද?"
    override fun forgot(text: String) = "අමතක කළා: \"$text\"."
    override fun noMemory(query: String) = "\"$query\" ගැන කිසිවක් සුරැකී නැහැ."
    override fun habitDone(title: String) = "\"$title\" අද කළා ලෙස සටහන් කළා."
    override fun habitAlreadyDone(title: String) = "\"$title\" අද දැනටමත් කර ඇත."
    override fun focusStarted(minutes: Int) = "විනාඩි $minutes ක focus timer එකක් පටන් ගත්තා."
    override fun notInFiles() = "ඔබේ සටහන්, මතකය හෝ ලේඛනවල ඒ ගැන කිසිවක් හමු වුණේ නැහැ."
    override fun fromSources(names: String) = "මූලාශ්‍ර: $names"
    override fun fromWikipedia(titles: String) = "විකිපීඩියාවෙන්: $titles"
    override fun notCheckedOnline() = "අන්තර්ජාලයට සම්බන්ධ වෙන්න බැරි වුණා. මේ උත්තරය මගේ මතකයෙන්, ඒ නිසා වැරදි වෙන්න පුළුවන්."
    override fun seeDoctor() = "මේ සාමාන්‍ය තොරතුරු පමණයි. ඔබේ සෞඛ්‍යය ගැන වෛද්‍යවරයෙක් හමුවන්න."
    override fun askGoogle() = "විකිපීඩියාවේ පැහැදිලි උත්තරයක් හමු වුණේ නැහැ. ඔබේ browser එකේ Google සෙවුමක් කරන්නද?"
    override fun lookupIsOff() = "අන්තර්ජාලයෙන් සෙවීම නිවා දමා ඇත. More > AI models තුළ එය සක්‍රිය කරන්න පුළුවන්."
    override fun wikipediaUnreachable() = "විකිපීඩියාවට සම්බන්ධ වෙන්න බැරි වුණා. අන්තර්ජාල සම්බන්ධතාව බලා නැවත උත්සාහ කරන්න."
    override fun dangerous(commands: String) = "⚠ පරිස්සමින්: $commands මගින් ඔබේ වැඩ මැකී යා හැක. ධාවනය කිරීමට පෙර පරීක්ෂා කරන්න."
    override fun cancelled() = "හරි, කිසිවක් වෙනස් කළේ නැහැ."
    override fun failed() = "සමාවන්න, එය සාර්ථක වුණේ නැහැ. කිසිවක් වෙනස් වුණේ නැහැ."
    override fun noModel() =
        "\"හෙට උදේ 8ට මට මතක් කරන්න\" හෝ \"අද මගේ වැඩ මොනවාද\" වැනි සරල විධාන මට කළ හැකියි. " +
            "ප්‍රශ්න සහ කතාබහ සඳහා More > AI models හි AI model එකක් එකතු කරන්න."
    override fun overdue() = "කල් ඉකුත්"
    override fun weekSummary(lastWeek: Boolean, tasks: Int, tasksBefore: Int, focusMinutes: Long, habitsPercent: Int?) = buildString {
        append(if (lastWeek) "පසුගිය සතියේ" else "මේ සතියේ මෙතෙක්").append(": ")
        append("කාර්ය $tasks ක් අවසන්")
        if (tasksBefore > 0) append(" (ඊට පෙර සතියේ $tasksBefore)")
        if (focusMinutes > 0) append(", focus ${hoursMinutes(focusMinutes, "පැය", "විනාඩි")}")
        if (habitsPercent != null) append(", පුරුදු $habitsPercent%")
        append(". වැඩි විස්තර More > Insights හි.")
    }
    override fun quietWeek(lastWeek: Boolean) =
        if (lastWeek) "පසුගිය සතියේ කිසිවක් සටහන් වී නැහැ." else "මේ සතියේ තවම කිසිවක් සටහන් වී නැහැ."

    override fun day(date: LocalDate, today: LocalDate) = when (date) {
        today -> "අද"
        today.plusDays(1) -> "හෙට"
        else -> "${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("si"))}"
    }
    override fun time(time: LocalTime): String {
        val h = if (time.hour % 12 == 0) 12 else time.hour % 12
        val part = if (time.hour < 12) "පෙ.ව." else "ප.ව."
        return "$part $h:${"%02d".format(time.minute)}"
    }
    override fun at(date: LocalDate, time: LocalTime?, today: LocalDate) =
        day(date, today) + (time?.let { " " + time(it) } ?: "")
}

private object SinglishPhrases : Phrases {
    override fun taskAdded(title: String, whenText: String?, reminder: Boolean) = buildString {
        append("Hari. \"$title\" add kala")
        if (whenText != null) append(" ($whenText)")
        if (reminder) append(", reminder ekakuth ekka")
        append('.')
    }
    override fun guessedPm(time: String) = "Mama eka $time vidiyata gaththa. Wena welawak nam kiyanna."
    override fun timePassed(whenText: String) = "$whenText dan pahu wela. Ekata wenuwata kawadada?"
    override fun noTitle() = "Task eke nama monawada?"
    override fun tasksHeader(range: TaskRange, count: Int) = when (range) {
        TaskRange.TODAY -> "Ada tasks $count k thiyenawa:"
        TaskRange.TOMORROW -> "Heta tasks $count k thiyenawa:"
        TaskRange.WEEK -> "Me sathiye tasks $count k thiyenawa:"
        TaskRange.OVERDUE -> "Parakku wela thiyena tasks $count k:"
        TaskRange.ALL -> "Open tasks $count k thiyenawa:"
    }
    override fun noTasks(range: TaskRange) = when (range) {
        TaskRange.TODAY -> "Adata tasks nehe."
        TaskRange.TOMORROW -> "Hetata tasks nehe."
        TaskRange.WEEK -> "Me sathiyata tasks nehe."
        TaskRange.OVERDUE -> "Parakku wela thiyena tasks nehe."
        TaskRange.ALL -> "Open tasks nehe."
    }
    override fun moreTasks(count: Int) = "…thawa $count k Tasks wala thiyenawa."
    override fun completed(title: String, next: Boolean) =
        "\"$title\" iwarai kiyala mark kala." + if (next) " Ilanga eka add kala." else ""
    override fun notFound(query: String) = "\"$query\" hoyaganna bari una."
    override fun whichOne(options: List<String>) = "Mona ekada? " + options.joinToString("; ") { "\"$it\"" }
    override fun confirmDeleteTask(title: String) = "\"$title\" task eka delete karannada? Aye ganna bae."
    override fun deletedTask(title: String) = "\"$title\" delete kala."
    override fun noteSaved() = "Notes wala save kala."
    override fun remembered(text: String) = "Mathaka thiyagannam: \"$text\". More > AI memory eken balanna puluwan."
    override fun confirmForget(text: String) = "\"$text\" amathaka karannada?"
    override fun forgot(text: String) = "Amathaka kala: \"$text\"."
    override fun noMemory(query: String) = "\"$query\" gena mukuth save karala nehe."
    override fun habitDone(title: String) = "\"$title\" ada kala kiyala mark kala."
    override fun habitAlreadyDone(title: String) = "\"$title\" ada kalin kala."
    override fun focusStarted(minutes: Int) = "Minithtu $minutes ka focus timer ekak start kala."
    override fun notInFiles() = "Oyage notes, memory, documents wala eka gana mukuth hambune nehe."
    override fun fromSources(names: String) = "From: $names"
    override fun fromWikipedia(titles: String) = "Wikipedia eken: $titles"
    override fun notCheckedOnline() = "Internet ekata connect wenna bari una. Me uththaraya mage mathakayen, e nisa waradi wenna puluwan."
    override fun seeDoctor() = "Me samanya thorathuru witharai. Oyage saukyaya gana doctor kenek hamuwenna."
    override fun askGoogle() = "Wikipedia eke pahadili uththarayak hambune nehe. Browser eke Google search ekak karannada?"
    override fun lookupIsOff() = "Online hoyana eka off. More > AI models walin on karanna puluwan."
    override fun wikipediaUnreachable() = "Wikipedia ekata connect wenna bari una. Internet eka balala aye try karanna."
    override fun dangerous(commands: String) = "⚠ Parissamen: $commands nisa oyage wada makila yanna puluwan. Run karanna kalin check karanna."
    override fun cancelled() = "Hari, mukuth wenas kale nehe."
    override fun failed() = "Sorry, eka une nehe. Mukuth wenas une nehe."
    override fun noModel() =
        "\"heta ude 8ta mata mathak karanna\" wage simple commands mata karanna puluwan. " +
            "Prashna walata More > AI models eken AI model ekak add karanna."
    override fun overdue() = "parakku"
    override fun weekSummary(lastWeek: Boolean, tasks: Int, tasksBefore: Int, focusMinutes: Long, habitsPercent: Int?) = buildString {
        append(if (lastWeek) "Giya sathiye" else "Me sathiye mechchara").append(": ")
        append("tasks $tasks k iwarai")
        if (tasksBefore > 0) append(" (kalin sathiye $tasksBefore)")
        if (focusMinutes > 0) append(", focus ${hoursMinutes(focusMinutes, "h", "min")}")
        if (habitsPercent != null) append(", habits $habitsPercent%")
        append(". Wadi wisthara More > Insights wala.")
    }
    override fun quietWeek(lastWeek: Boolean) =
        if (lastWeek) "Giya sathiye mukuth record wela naha." else "Me sathiye thama mukuth record wela naha."

    override fun day(date: LocalDate, today: LocalDate) = when (date) {
        today -> "ada"
        today.plusDays(1) -> "heta"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    }
    override fun time(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    override fun at(date: LocalDate, time: LocalTime?, today: LocalDate) =
        day(date, today) + (time?.let { " " + time(it) } ?: "")
}

/** "3 h 20 min", "45 min", "2 h" with the given unit words. */
private fun hoursMinutes(minutes: Long, hours: String, mins: String): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "$m $mins"
        m == 0L -> "$h $hours"
        else -> "$h $hours $m $mins"
    }
}
