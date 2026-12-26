package com.lifepilot.agent.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** What [WhenParser] found in a request. */
data class WhenResult(
    val date: LocalDate?,
    val time: LocalTime?,
    /** The request with the date and time words taken out (used for the task title). */
    val remainder: String,
    /** "at 8" with no am/pm and no morning/evening word: the app guessed, so it should say which. */
    val ambiguousAmPm: Boolean = false,
) {
    val found: Boolean get() = date != null || time != null
}

/**
 * Finds a date and time in English, Singlish (Sinhala written in Latin letters) and Sinhala.
 * Done in plain code, not by the language model: small models get dates wrong, and this is
 * fast, exact and testable.
 *
 * Examples: "tomorrow at 8 pm", "next friday 9:30", "in 20 minutes", "5 jan", "heta ude 8ta",
 * "ada hawasa 6ta", "හෙට උදේ 8ට", "විනාඩි 10කින්".
 */
object WhenParser {

    private enum class Period(val defaultTime: LocalTime) {
        MORNING(LocalTime.of(9, 0)),
        AFTERNOON(LocalTime.of(14, 0)),
        EVENING(LocalTime.of(18, 0)),
        NIGHT(LocalTime.of(20, 0)),
    }

    // Word edges that also work for Sinhala letters and their vowel signs.
    private const val B0 = "(?<![\\p{L}\\p{M}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{M}\\p{N}])"

    // The group keeps the word edges on every alternative ("a|b" would bound only "a" on the left).
    private fun rx(body: String) = Regex("$B0(?:$body)$B1")

    /** A match copied out before its text is blanked; [MatchResult] reads its groups lazily. */
    private class Taken(val groupValues: List<String>)

    private val inAmount = listOf(
        rx("in\\s+(\\d{1,3})\\s*(minutes?|mins?|hours?|hrs?|days?|weeks?)"),
        // Singlish: "vinadi 10kin", "paya 2kin", "dawas 3kin"
        rx("(?:vinadi|winadi|minithtu|minittu)\\s*(\\d{1,3})\\s*(?:kin|ki)()"),
        rx("(?:paya|peya)\\s*(\\d{1,3})\\s*(?:kin|ki)()"),
        rx("(?:dawas|dawasa|dina)\\s*(\\d{1,3})\\s*(?:kin|ki)()"),
        // Sinhala: "විනාඩි 10කින්", "පැය 2කින්", "දින 3කින්"
        rx("විනාඩි\\s*(\\d{1,3})\\s*කින්()"),
        rx("පැය\\s*(\\d{1,3})\\s*කින්()"),
        rx("(?:දින|දවස්)\\s*(\\d{1,3})\\s*කින්()"),
    )

    private val months = mapOf(
        "jan" to Month.JANUARY, "feb" to Month.FEBRUARY, "mar" to Month.MARCH, "apr" to Month.APRIL,
        "may" to Month.MAY, "jun" to Month.JUNE, "jul" to Month.JULY, "aug" to Month.AUGUST,
        "sep" to Month.SEPTEMBER, "oct" to Month.OCTOBER, "nov" to Month.NOVEMBER, "dec" to Month.DECEMBER,
    )
    private const val MONTH = "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
    private val isoDate = rx("(\\d{4})-(\\d{1,2})-(\\d{1,2})")
    private val dayMonth = rx("(?:on\\s+)?(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?$MONTH")
    private val monthDay = rx("(?:on\\s+)?$MONTH\\s+(\\d{1,2})(?:st|nd|rd|th)?")

    private val dayAfterTomorrow = rx("(?:the\\s+)?day\\s+after\\s+tomorrow|anidda|aniddata|අනිද්දා|අනිද්දාට")
    private val tonight = rx("tonight|ada\\s+(?:raa|rae|re)|අද\\s+රෑ")
    private val tomorrow = rx("tomorrow|tmrw|tmr|heta|hetata|හෙට|හෙටට")
    private val today = rx("today|ada|adama|අද")

    private val weekdays: List<Pair<Regex, DayOfWeek>> = listOf(
        DayOfWeek.MONDAY to "monday|mon|sanduda|sandudata|සඳුදා|සදුදා",
        DayOfWeek.TUESDAY to "tuesday|tues|tue|angaharuwada|angaharuwadata|අඟහරුවාදා|අගහරුවාදා",
        DayOfWeek.WEDNESDAY to "wednesday|wed|badada|badadata|බදාදා",
        DayOfWeek.THURSDAY to "thursday|thurs|thu|brahaspathinda|brahaspathindata|බ්රහස්පතින්දා|බ්\u200Dරහස්පතින්දා",
        DayOfWeek.FRIDAY to "friday|fri|sikurada|sikuradata|සිකුරාදා",
        DayOfWeek.SATURDAY to "saturday|senasurada|senasuradata|සෙනසුරාදා",
        DayOfWeek.SUNDAY to "sunday|irida|iridata|ඉරිදා",
    ).map { (day, names) -> rx("(?:(?:on|next|this)\\s+)?(?:$names)(?:ට)?") to day }

    // Times. Group 1 hour, group 2 minutes (optional), group 3 am/pm (optional).
    private val clockTimes = listOf(
        rx("(?:at\\s+|@\\s*)?(\\d{1,2})[:.](\\d{2})\\s*(am|pm|a\\.m\\.|p\\.m\\.)?(?:\\s*(?:ta|ට))?"),
        rx("(?:at\\s+|@\\s*)?(\\d{1,2})()\\s*(am|pm|a\\.m\\.|p\\.m\\.)"),
        rx("at\\s+(\\d{1,2})()()(?:\\s*o'?clock)?"),
        rx("(\\d{1,2})()()\\s*o'?clock"),
        rx("(\\d{1,2})()()\\s*(?:ta|ට)"),
    )
    private val noon = rx("(?:at\\s+)?(?:noon|midday|mid-day)")

    private val periods: List<Pair<Regex, Period>> = listOf(
        Period.MORNING to "(?:in\\s+the\\s+)?morning|ude|udeta|udee|උදේ|උදෙ|උදේට",
        Period.AFTERNOON to "(?:in\\s+the\\s+)?afternoon|dawal|dawalta|දවල්|දවල්ට",
        Period.EVENING to "(?:in\\s+the\\s+)?evening|hawasa|hawase|hawasata|හවස|හවසට",
        Period.NIGHT to "(?:at\\s+)?night|raa|rae|reta|raathriya|රෑ|රෑට|රාත්රී|රාත්\u200Dරී",
    ).map { (period, words) -> rx(words) to period }

    fun parse(text: String, now: LocalDateTime): WhenResult {
        // Lower case one character at a time keeps every index the same as in [text].
        val work = StringBuilder(text.length).apply { text.forEach { append(it.lowercaseChar()) } }
        val used = BooleanArray(text.length)

        fun take(regex: Regex): Taken? {
            val match = regex.find(work) ?: return null
            val taken = Taken(match.groupValues.toList())
            for (i in match.range) {
                used[i] = true
                work.setCharAt(i, ' ')
            }
            return taken
        }

        val todayDate = now.toLocalDate()
        var date: LocalDate? = null
        var time: LocalTime? = null
        var period: Period? = null
        var ambiguous = false

        // 1. "in 20 minutes": sets both day and time.
        for ((index, regex) in inAmount.withIndex()) {
            val match = take(regex) ?: continue
            val amount = match.groupValues[1].toLongOrNull() ?: continue
            val unit = match.groupValues[2]
            val at = when {
                index == 0 && unit.startsWith("min") -> now.plusMinutes(amount)
                index == 0 && unit.startsWith("h") -> now.plusHours(amount)
                index == 0 && unit.startsWith("d") -> now.plusDays(amount)
                index == 0 -> now.plusWeeks(amount)
                index == 1 || index == 4 -> now.plusMinutes(amount)
                index == 2 || index == 5 -> now.plusHours(amount)
                else -> now.plusDays(amount)
            }
            date = at.toLocalDate()
            // "in 3 days" is a day, not a moment; "in 20 minutes" is a moment.
            val isDays = index == 3 || index == 6 || index == 0 && (unit.startsWith("d") || unit.startsWith("w"))
            if (!isDays) time = at.toLocalTime().withSecond(0).withNano(0)
            break
        }

        // 2. Calendar dates.
        if (date == null) {
            take(isoDate)?.let { m ->
                date = runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
            }
        }
        if (date == null) {
            val dm = take(dayMonth)
            val md = if (dm == null) take(monthDay) else null
            val (dayText, monthText) = when {
                dm != null -> dm.groupValues[1] to dm.groupValues[2]
                md != null -> md.groupValues[2] to md.groupValues[1]
                else -> null to null
            }
            if (dayText != null && monthText != null) {
                val month = months[monthText.take(3)]
                val day = dayText.toInt()
                if (month != null) {
                    date = runCatching { LocalDate.of(todayDate.year, month, day) }.getOrNull()
                        ?.let { if (it < todayDate) it.plusYears(1) else it }
                }
            }
        }

        // 3. Day words.
        if (date == null) {
            when {
                take(dayAfterTomorrow) != null -> date = todayDate.plusDays(2)
                take(tonight) != null -> {
                    date = todayDate
                    period = Period.NIGHT
                }
                take(tomorrow) != null -> date = todayDate.plusDays(1)
                take(today) != null -> date = todayDate
                else -> for ((regex, day) in weekdays) {
                    if (take(regex) != null) {
                        date = todayDate.with(TemporalAdjusters.next(day))
                        break
                    }
                }
            }
        }

        // 4. Part of the day ("ude", "evening"): decides am or pm.
        if (period == null) {
            for ((regex, p) in periods) {
                if (take(regex) != null) {
                    period = p
                    break
                }
            }
        }

        // 5. Clock time.
        if (time == null) {
            if (take(noon) != null) {
                time = LocalTime.NOON
            } else {
                for (regex in clockTimes) {
                    val match = take(regex) ?: continue
                    val hour = match.groupValues[1].toIntOrNull() ?: continue
                    val minute = match.groupValues[2].ifEmpty { "0" }.toIntOrNull() ?: continue
                    val marker = match.groupValues[3].replace(".", "")
                    if (minute > 59 || hour > 23) continue
                    val resolved = resolveHour(hour, marker, period, date, now)
                    time = LocalTime.of(resolved.first, minute)
                    ambiguous = resolved.second
                    break
                }
            }
        }
        if (time == null && period != null) time = period.defaultTime

        // A time without a day means the next time it comes round.
        if (date == null && time != null) {
            date = if (time > now.toLocalTime()) todayDate else todayDate.plusDays(1)
        }

        val remainder = buildString {
            text.forEachIndexed { i, c -> append(if (used[i]) ' ' else c) }
        }.replace(Regex("\\s+"), " ").trim().trim(',', '.', '-', ' ')

        return WhenResult(date = date, time = time, remainder = remainder, ambiguousAmPm = ambiguous)
    }

    /** Returns the 24-hour hour and whether am/pm was a guess. */
    private fun resolveHour(hour: Int, marker: String, period: Period?, date: LocalDate?, now: LocalDateTime): Pair<Int, Boolean> {
        if (hour == 0 || hour > 12) return hour to false
        when (marker) {
            "am" -> return (if (hour == 12) 0 else hour) to false
            "pm" -> return (if (hour == 12) 12 else hour + 12) to false
        }
        when (period) {
            Period.MORNING -> return (if (hour == 12) 0 else hour) to false
            Period.AFTERNOON, Period.EVENING, Period.NIGHT -> return (if (hour == 12) 12 else hour + 12) to false
            null -> Unit
        }
        if (hour == 12) return 12 to false
        // No hint: 7–11 is usually morning, 1–6 afternoon or evening.
        val guess = if (hour in 1..6) hour + 12 else hour
        val other = if (guess >= 12) guess - 12 else guess + 12
        // Today, prefer the one still ahead.
        if (date == null || date == now.toLocalDate()) {
            val nowTime = now.toLocalTime()
            if (LocalTime.of(guess, 0) <= nowTime && LocalTime.of(other, 0) > nowTime) return other to true
        }
        return guess to true
    }
}
