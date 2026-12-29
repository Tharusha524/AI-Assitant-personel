package com.lifepilot.agent.phone

import com.lifepilot.domain.phone.SettingsPage
import java.time.DayOfWeek

/**
 * Recognises phone commands with plain rules, in English, Singlish and Sinhala. The language
 * model never controls the phone. For short commands (light, volume, settings) every word must
 * be a known one, so "why does my flashlight turn off?" is a question and does nothing.
 */
object PhoneCommands {
    private val ic = setOf(RegexOption.IGNORE_CASE)

    /** Everything except opening apps, which is so general that it must be tried last. */
    fun parse(text: String): PhoneAction? {
        val clean = clean(text)
        val words = words(clean)
        if (words.isEmpty() || words.size > MAX_WORDS) return null
        return timer(clean) ?: alarm(clean) ?: flashlight(words) ?: volume(words) ?: settings(words)
    }

    fun parseOpenApp(text: String): PhoneAction.OpenApp? {
        if ('?' in text) return null
        val clean = clean(text)
        val name = OPEN.firstNotNullOfOrNull { it.find(clean) }?.groupValues?.get(1)?.trim() ?: return null
        if (name.isEmpty() || words(name).size > 5) return null
        return PhoneAction.OpenApp(name)
    }

    /** Without "can you", "please" and the end mark. */
    private fun clean(text: String): String = text.trim()
        .replace("\u200D", "")
        // Before the end mark goes: speech is often written down as "6 a.m."
        .replace(Regex("\\b([ap])\\.\\s?m\\b\\.?", ic), "$1m")
        .replace(Regex("^(?:(?:hey|hi|ok|okay)[, ]+)?(?:(?:can|could|will|would)\\s+you\\s+)?(?:please\\s+|pls\\s+)?", ic), "")
        .replace(Regex("[,\\s]*(?:please|pls)?\\s*[.!?]*\\s*$", ic), "")
        .replace(Regex("\\bwi[- ]fi\\b", ic), "wifi")
        // The last ones are what speech recognition has made of it.
        .replace(Regex("\\b(?:flash|glass|flesh|flush|black)[- ]?lights?\\b", ic), "flashlight")
        .trim()

    private fun words(text: String): List<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }

    // ---- Google search in the browser
    private val webSearch = listOf(
        Regex("^(?:google|search\\s+(?:(?:on|in)\\s+)?google)\\s+(?:for\\s+|about\\s+)?(.+)$", ic),
        Regex("^(?:search|look\\s+up|find)\\s+(?:for\\s+)?(.+?)\\s+(?:on|in|with)\\s+google$", ic),
        Regex("^google\\s+(?:eken|eke)\\s+(.+?)\\s+(?:hoyanna|balanna|search\\s+karanna)$", ic),
        Regex("^(?:google|ගූගල්)\\s*(?:එකෙන්|එකේ)\\s+(.+?)\\s+(?:හොයන්න|බලන්න)$", ic),
    )
    /** "google maps" is an app; "google is slow" and "google's founder" are not searches. */
    private val notSearched = Regex("^(?:maps?|play|chrome|drive|photos?|docs?|pay|translate|earth|meet|is|was|are|and|has|eken|eke|එකෙන්|එකේ)\\b", ic)

    fun parseWebSearch(text: String): PhoneAction.SearchWeb? {
        val clean = clean(text)
        return webSearch.reversed().firstNotNullOfOrNull { it.find(clean) }?.groupValues?.get(1)?.trim()
            ?.takeIf { it.length in 2..200 && !notSearched.containsMatchIn(it) }?.let(PhoneAction::SearchWeb)
    }

    // ---- Open an app
    private val OPEN = listOf(
        Regex("^(?:open|launch)\\s+(?:up\\s+)?(?:the\\s+|my\\s+)?(?:app\\s+)?(.+?)(?:\\s+(?:app|application))?$", ic),
        Regex("^(.+?)(?:\\s+app)?(?:\\s+eka)?\\s+(?:open\\s+(?:karanna|krnna|karapan|karannako)|arinna|arinnako)$", ic),
        Regex("^(.+?)(?:\\s+ඇප්)?(?:\\s+එක)?\\s+(?:(?:විවෘත|ඕපන්|ඔපන්)\\s*කරන්න|අරින්න)$"),
    )

    // ---- Alarm
    private const val ALARM = "(?:alarms?|එලාම්|ඇලාම්|එළාම්)"
    private val alarmWord = Regex("(?<![\\p{L}\\p{M}])$ALARM(?![\\p{L}\\p{M}])", ic)
    private val alarmSet = Regex("^(?:(?:set|create|add|make|put|schedule|new)\\s.*\\balarm\\b|alarm\\s+(?:for|at|in|tomorrow|every|\\d))", ic)
    private val alarmSetSinhala = Regex("\\b(?:danna|dannako|thiyanna|tiyanna|thiyannako|hadanna|set\\s+karanna)\\b|දාන්න|තියන්න|හදන්න|සකසන්න", ic)
    private val changeStart = Regex("^(?:show|list|open|cancel|delete|remove|stop|disable|change|edit|(?:turn|switch)\\s+off)\\s", ic)
    private val changeSinhala = Regex("\\b(?:ain|makanna|cancel|off|pennanna)\\b|මකන්න|අයින්|පෙන්වන්න|නවත්තන්න", ic)
    private val wakeMe = Regex("^wake\\s+me(?:\\s+up)?\\s+", ic)
    private val alarmFiller = Regex(
        "^(?:set|create|add|make|put|schedule|new)\\s+(?:up\\s+)?(?:(?:an?|the|my|new)\\s+)*|(?<![\\p{L}\\p{M}])(?:ekak|eka|danna|dannako|thiyanna|tiyanna|thiyannako|hadanna|set\\s+karanna|mata|එකක්|දාන්න|තියන්න|හදන්න|සකසන්න|මට)(?![\\p{L}\\p{M}])",
        ic,
    )

    private fun alarm(text: String): PhoneAction? {
        wakeMe.find(text)?.let { m ->
            val rest = text.substring(m.range.last + 1)
            // "wake me up when it's over" has no time, so it is not an alarm.
            return if (rest.any { it.isDigit() } || CLOCK_WORD.containsMatchIn(rest)) setAlarm(rest) else null
        }
        if (!alarmWord.containsMatchIn(text)) return null
        return when {
            alarmSet.containsMatchIn(text) -> setAlarm(text)
            changeStart.containsMatchIn(text) || changeSinhala.containsMatchIn(text) -> PhoneAction.ShowClock(timers = false)
            alarmSetSinhala.containsMatchIn(text) -> setAlarm(text)
            else -> null
        }
    }

    private fun setAlarm(text: String): PhoneAction.SetAlarm {
        val (days, rest) = repeatDays(text)
        return PhoneAction.SetAlarm(timeWords(rest.replace(alarmFiller, " ").replace(alarmWord, " ")), days)
    }

    private val everyDay = Regex("\\b(?:every\\s*day|daily|every\\s+(?:morning|night|evening)|hema\\s*dama|hemadama)\\b|හැමදාම|සෑම\\s*දිනකම", ic)
    private val weekdays = Regex("\\b(?:(?:on|every)\\s+)?(?:weekdays?|week\\s+days)\\b", ic)
    private val weekends = Regex("\\b(?:(?:on|at)\\s+)?(?:(?:the|every)\\s+)?weekends?\\b", ic)
    private const val DAY = "(?:mon|tues|wednes|thurs|fri|satur|sun)days?"
    private val everyNamed = Regex("\\bevery\\s+($DAY(?:(?:\\s*,\\s*|\\s+and\\s+|\\s*,\\s*and\\s+)$DAY)*)\\b", ic)

    private fun repeatDays(text: String): Pair<Set<DayOfWeek>, String> {
        everyDay.find(text)?.let { m ->
            // "every morning at 6": the part of the day still decides am or pm.
            val part = Regex("morning|night|evening", ic).find(m.value)?.value.orEmpty()
            return DayOfWeek.entries.toSet() to text.replaceRange(m.range, " $part ")
        }
        weekdays.find(text)?.let { m -> return (DayOfWeek.entries.toSet() - WEEKEND) to text.replaceRange(m.range, " ") }
        weekends.find(text)?.let { m -> return WEEKEND to text.replaceRange(m.range, " ") }
        everyNamed.find(text)?.let { m ->
            val named = DayOfWeek.entries.filter { it.name.lowercase() in m.value.lowercase() }.toSet()
            return named to text.replaceRange(m.range, " ")
        }
        return emptySet<DayOfWeek>() to text
    }

    private val numbers = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve")
    private val CLOCK_WORD = Regex("\\b(?:(?:at|for|to|by)\\s+(?:${numbers.joinToString("|")})|noon|midday)\\b", ic)

    /** "for 6" and "for six" become "at 6", the way the time reader expects. */
    private fun timeWords(text: String): String {
        val digits = CLOCK_WORD.replace(text) { m ->
            val n = numbers.indexOf(m.value.lowercase().substringAfterLast(' '))
            if (n >= 0) "at ${n + 1}" else m.value
        }
        val at = digits.replace(Regex("\\b(?:for|to|by)\\s+(?=\\d{1,2}(?!\\d))", ic), "at ")
        // Only a bare hour is left ("alarm 6"): that is the time.
        val bare = Regex("(?<![\\d:.\\p{L}]|at |in )\\b\\d{1,2}\\b(?!\\s*(?:[:.]\\d|am\\b|pm\\b|a\\.m|p\\.m|o'?clock|ta\\b|ට|min|hour|hr))", ic)
        return (if (Regex("\\d+").findAll(at).count() == 1) at.replace(bare) { "at ${it.value}" } else at)
            .replace(Regex("\\s+"), " ").trim()
    }

    // ---- Timer
    private val timerWord = Regex("\\btimers?\\b|ටයිමර්", ic)
    private val notThisTimer = Regex("\\b(?:focus|pomodoro)\\b", ic)
    private val timerStart = Regex("^(?:(?:set|start|create|add|make|put|run|begin|new)\\s|timer(?:\\s+(?:for\\s+)?\\d|$)|(?:an?\\s+)?\\d[\\w\\s.-]*\\btimer$)", ic)
    private const val AMOUNT = "(?<![\\d.])(\\d+(?:\\.\\d+)?|an?|${"one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve"}|fifteen|twenty|thirty|forty|forty[- ]five|fifty|sixty|ninety)"
    private val more = mapOf("fifteen" to 15, "twenty" to 20, "thirty" to 30, "forty" to 40, "forty-five" to 45, "forty five" to 45, "fifty" to 50, "sixty" to 60, "ninety" to 90)
    private val english = listOf(
        Regex("\\b$AMOUNT[\\s-]*(?:hours?|hrs?)\\b", ic) to 3600,
        Regex("\\b$AMOUNT[\\s-]*(?:minutes?|mins?)\\b", ic) to 60,
        Regex("\\b$AMOUNT[\\s-]*(?:seconds?|secs?)\\b", ic) to 1,
    )
    private val sinhala = listOf(
        Regex("(?:\\b(?:paya|peya)|පැය)\\s*(\\d+)", ic) to 3600,
        Regex("(?:\\b(?:vinadi|winadi|minithtu|minittu)|විනාඩි|මිනිත්තු)\\s*(\\d+)", ic) to 60,
        Regex("(?:\\b(?:thappara|tatpara)|තත්පර)\\s*(\\d+)", ic) to 1,
    )

    private fun timer(text: String): PhoneAction? {
        if (!timerWord.containsMatchIn(text) || notThisTimer.containsMatchIn(text)) return null
        return when {
            timerStart.containsMatchIn(text) -> PhoneAction.StartTimer(seconds(text))
            changeStart.containsMatchIn(text) || changeSinhala.containsMatchIn(text) -> PhoneAction.ShowClock(timers = true)
            alarmSetSinhala.containsMatchIn(text) -> PhoneAction.StartTimer(seconds(text))
            else -> null
        }
    }

    internal fun seconds(raw: String): Int? {
        val text = raw
            .replace(Regex("\\ban?\\s+hour\\s+and\\s+a\\s+half\\b", ic), "90 minutes")
            .replace(Regex("\\bhalf\\s+(?:an?\\s+)?hour\\b", ic), "30 minutes")
            .replace(Regex("\\bhalf\\s+a\\s+minute\\b", ic), "30 seconds")
        // "2 and a half minutes" is not understood, so ask instead of setting a wrong time.
        if (Regex("\\bhalf\\b", ic).containsMatchIn(text)) return null
        var total = 0.0
        for ((regex, unit) in english + sinhala) {
            val said = regex.find(text)?.groupValues?.get(1)?.lowercase() ?: continue
            val amount = said.toDoubleOrNull() ?: when (said) {
                "a", "an" -> 1.0
                else -> (more[said] ?: (numbers.indexOf(said) + 1)).toDouble()
            }
            total += amount * unit
        }
        return total.takeIf { it >= 1 && it <= MAX_TIMER_SECONDS }?.toInt()
    }

    // ---- Short commands where every word must be known
    private val polite = setOf("the", "a", "my", "me", "for", "it", "now", "phone", "phone's", "s", "to", "mata", "mage", "eka", "මගේ", "මට", "එක", "දැන්")
    private val doing = setOf("turn", "switch", "put", "set", "make", "karanna", "krnna", "karapan", "karannako", "කරන්න")
    private val onWords = setOf("on", "danna", "dannako", "දාන්න", "ඔන්")
    private val offWords = setOf("off", "niwanna", "nivanna", "නිවන්න", "ඕෆ්")

    /**
     * A short sentence that is nearly a phone command, for example because one word was heard
     * wrongly. The user is asked first ("Did you mean…?"), which is much quicker than the
     * language model, and the model could not do it anyway.
     */
    fun guess(text: String): PhoneAction? {
        if ('?' in text) return null
        val clean = clean(text)
        val words = words(clean)
        if (words.size > 6 || words.any { it in notCommands }) return null
        val strange = words.count { !(it in lights || it in sounds || it in soundOther || it in up || it in down || it in polite || it in doing || it in onWords || it in offWords || it == "one") }
        return when {
            words.any { it == "flashlight" || it == "torch" } && strange <= 1 -> PhoneAction.Flashlight(on = words.none { it in offWords || it == "of" })
            "volume" in words && strange <= 1 && words.any { it in up } != words.any { it in down } ->
                PhoneAction.Volume(if (words.any { it in up }) VolumeChange.Up else VolumeChange.Down)
            else -> null
        }
    }

    /** Words of a normal sentence about a light or the volume, not a command. */
    private val notCommands = setOf(
        "what", "why", "how", "who", "when", "where", "which", "is", "are", "was", "does", "do", "did", "i", "buy", "bought", "find", "lost",
        "need", "want", "tell", "explain", "about", "add", "task", "note", "remind", "remember", "delete", "not", "don",
    )

    private fun onOff(words: List<String>): Boolean? {
        val off = words.any { it in offWords }
        // "off eka danna" does not exist, but "on" and "off" together are unclear.
        return when {
            off && "on" in words -> null
            off -> false
            words.any { it in onWords } -> true
            else -> null
        }
    }

    private val lights = setOf("flashlight", "torch", "torchlight", "flash", "light", "ටෝච්", "ෆ්ලෑෂ්")

    private fun flashlight(words: List<String>): PhoneAction? {
        if (words.none { it in lights } || !words.all { it == "one" || it in lights || it in polite || it in doing || it in onWords || it in offWords }) return null
        // "On flashlight" is often heard as "one flashlight".
        return onOff(words.map { if (it == "one") "on" else it })?.let { PhoneAction.Flashlight(it) }
    }

    private val sounds = setOf("volume", "sound", "audio", "media", "music", "sadde", "saddaya", "සද්දය", "සද්දෙ", "ශබ්දය", "වොලියුම්")
    private val up = setOf("up", "increase", "raise", "louder", "higher", "wadi", "wedi", "වැඩි")
    private val down = setOf("down", "decrease", "reduce", "lower", "quieter", "adu", "අඩු")
    private val soundAlone = setOf("louder", "quieter", "mute", "unmute")
    private val soundOther = setOf("mute", "unmute", "max", "maximum", "full", "percent", "level", "at")

    private fun volume(words: List<String>): PhoneAction? {
        if (words.none { it in sounds || it in soundAlone }) return null
        val number = words.mapNotNull { it.toIntOrNull() }.singleOrNull()
        val known = words.all {
            it in sounds || it in up || it in down || it in soundOther || it in polite || it in doing || it in onWords || it in offWords || it.toIntOrNull() != null
        }
        if (!known || words.any { it in up } && words.any { it in down }) return null
        val change = when {
            "unmute" in words -> VolumeChange.Unmute
            "mute" in words -> VolumeChange.Mute
            number != null -> if (number in 0..100) VolumeChange.To(number) else return null
            words.any { it == "max" || it == "maximum" || it == "full" } -> VolumeChange.To(100)
            words.any { it in up } -> VolumeChange.Up
            words.any { it in down } -> VolumeChange.Down
            // "turn on the music" is not about the volume.
            "music" in words || "media" in words -> return null
            else -> if (onOff(words) ?: return null) VolumeChange.Unmute else VolumeChange.Mute
        }
        return PhoneAction.Volume(change)
    }

    private val pages = mapOf(
        "wifi" to SettingsPage.WIFI, "වයිෆයි" to SettingsPage.WIFI,
        "bluetooth" to SettingsPage.BLUETOOTH, "බ්ලූටූත්" to SettingsPage.BLUETOOTH,
        "data" to SettingsPage.MOBILE_DATA, "ඩේටා" to SettingsPage.MOBILE_DATA,
        "hotspot" to SettingsPage.HOTSPOT, "tethering" to SettingsPage.HOTSPOT,
        "airplane" to SettingsPage.AIRPLANE, "aeroplane" to SettingsPage.AIRPLANE, "flight" to SettingsPage.AIRPLANE,
        "location" to SettingsPage.LOCATION, "gps" to SettingsPage.LOCATION,
        "sound" to SettingsPage.SOUND, "volume" to SettingsPage.SOUND, "ringtone" to SettingsPage.SOUND,
        "display" to SettingsPage.DISPLAY, "brightness" to SettingsPage.DISPLAY, "screen" to SettingsPage.DISPLAY,
        "battery" to SettingsPage.BATTERY, "storage" to SettingsPage.STORAGE,
        "date" to SettingsPage.DATE_TIME, "time" to SettingsPage.DATE_TIME,
    )
    private val switchable = setOf(
        SettingsPage.WIFI, SettingsPage.BLUETOOTH, SettingsPage.MOBILE_DATA, SettingsPage.HOTSPOT, SettingsPage.AIRPLANE, SettingsPage.LOCATION,
    )
    private val opening = setOf("open", "show", "go", "arinna", "අරින්න", "විවෘත", "ඕපන්")
    private val settingsWords = setOf("settings", "setting", "සෙටින්ග්ස්", "සැකසුම්")
    private val settingsOther = setOf("mobile", "mode", "page", "and", "in", "menu")

    private fun settings(words: List<String>): PhoneAction? {
        val known = words.all {
            it in pages || it in opening || it in settingsWords || it in settingsOther || it in polite || it in doing || it in onWords || it in offWords
        }
        if (!known) return null
        val asked = words.mapNotNull { pages[it] }.distinct()
        val saysSettings = words.any { it in settingsWords }
        val opens = words.any { it in opening }
        if (asked.isEmpty()) return if (saysSettings) PhoneAction.OpenSettings(SettingsPage.MAIN, toSwitch = false) else null
        val page = asked.singleOrNull() ?: return null
        val switches = page in switchable && !saysSettings && !opens && onOff(words) != null
        return if (saysSettings || opens || switches) PhoneAction.OpenSettings(page, switches) else null
    }

    private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    private const val MAX_WORDS = 20
    private const val MAX_TIMER_SECONDS = 24 * 3600
}
