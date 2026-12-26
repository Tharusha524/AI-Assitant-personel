package com.lifepilot.agent.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WhenParserTest {

    // Saturday 26 December 2026, 10:00.
    private val now = LocalDateTime.of(2026, 12, 26, 10, 0)
    private val today = now.toLocalDate()
    private val tomorrow = today.plusDays(1)

    private fun parse(text: String) = WhenParser.parse(text, now)

    private fun assertWhen(text: String, date: LocalDate?, time: LocalTime?, remainder: String? = null) {
        val result = parse(text)
        assertEquals("date for \"$text\"", date, result.date)
        assertEquals("time for \"$text\"", time, result.time)
        if (remainder != null) assertEquals("remainder for \"$text\"", remainder, result.remainder)
    }

    @Test
    fun englishExamples() {
        assertWhen("Remind me to study Python tomorrow at 8 PM", tomorrow, LocalTime.of(20, 0), "Remind me to study Python")
        assertWhen("Create a reminder for tomorrow at 8 AM", tomorrow, LocalTime.of(8, 0))
        assertWhen("call mom tonight", today, LocalTime.of(20, 0), "call mom")
        assertWhen("pay rent on friday", LocalDate.of(2027, 1, 1), null, "pay rent")
        assertWhen("gym next monday 6:30", LocalDate.of(2026, 12, 28), LocalTime.of(18, 30), "gym")
        assertWhen("submit report on 5 jan", LocalDate.of(2027, 1, 5), null, "submit report")
        assertWhen("dentist march 3rd at 9:15am", LocalDate.of(2027, 3, 3), LocalTime.of(9, 15), "dentist")
        assertWhen("exam 2027-02-14", LocalDate.of(2027, 2, 14), null, "exam")
        assertWhen("lunch at noon", today, LocalTime.NOON, "lunch")
        assertWhen("water plants day after tomorrow", today.plusDays(2), null, "water plants")
    }

    @Test
    fun relativeAmounts() {
        assertWhen("check oven in 20 minutes", today, LocalTime.of(10, 20), "check oven")
        assertWhen("in 3 hours stretch", today, LocalTime.of(13, 0), "stretch")
        assertWhen("follow up in 2 days", today.plusDays(2), null, "follow up")
        assertWhen("vinadi 10kin tea eka", today, LocalTime.of(10, 10), "tea eka")
        assertWhen("විනාඩි 15කින් මතක් කරන්න", today, LocalTime.of(10, 15), "මතක් කරන්න")
        assertWhen("පැය 2කින් බෙහෙත්", today, LocalTime.of(12, 0), "බෙහෙත්")
    }

    @Test
    fun singlishExamples() {
        assertWhen("Heta ude 8ta mata mathak karanna", tomorrow, LocalTime.of(8, 0), "mata mathak karanna")
        assertWhen("ada hawasa 6ta gym", today, LocalTime.of(18, 0), "gym")
        assertWhen("ada raa 9.30ta call karanna", today, LocalTime.of(21, 30), "call karanna")
        assertWhen("sikurada assignment eka", LocalDate.of(2027, 1, 1), null, "assignment eka")
        assertWhen("anidda ude", today.plusDays(2), LocalTime.of(9, 0))
    }

    @Test
    fun sinhalaExamples() {
        assertWhen("මට හෙට උදේ 8ට මතක් කරන්න.", tomorrow, LocalTime.of(8, 0), "මට මතක් කරන්න")
        assertWhen("අද හවස 5ට පන්තිය", today, LocalTime.of(17, 0), "පන්තිය")
        assertWhen("අද රෑ 10ට", today, LocalTime.of(22, 0))
        assertWhen("සඳුදා රැස්වීම", LocalDate.of(2026, 12, 28), null, "රැස්වීම")
        // The same word typed with the zero-width joiner some keyboards insert.
        assertWhen("බ්\u200Dරහස්පතින්දා විභාගය", LocalDate.of(2026, 12, 31), null, "විභාගය")
    }

    @Test
    fun timeWithoutDayIsTheNextTimeItComesRound() {
        assertWhen("at 9:00", today, LocalTime.of(21, 0)) // 9:00 has passed today, 21:00 has not
        assertWhen("at 9:00 am", tomorrow, LocalTime.of(9, 0))
        assertWhen("at 11:00", today, LocalTime.of(11, 0))
        assertWhen("at 19:30", today, LocalTime.of(19, 30))
        assertWhen("evening", today, LocalTime.of(18, 0))
    }

    @Test
    fun bareHourIsMarkedAsAGuess() {
        val result = parse("call bank at 8")
        // 8:00 has passed at 10:00, 20:00 has not.
        assertEquals(LocalTime.of(20, 0), result.time)
        assertEquals(today, result.date)
        assertTrue(result.ambiguousAmPm)

        assertFalse(parse("call bank at 8 pm").ambiguousAmPm)
        assertFalse(parse("heta ude 8ta").ambiguousAmPm)
        assertEquals(LocalTime.of(8, 0), parse("tomorrow at 8").time)
    }

    @Test
    fun numbersInTheTitleAreNotTimes() {
        val result = parse("buy 2 apples")
        assertFalse(result.found)
        assertEquals("buy 2 apples", result.remainder)
        assertNull(parse("read chapter 12").time)
        // "mon" inside a word is not Monday.
        assertFalse(parse("pay money").found)
    }

    @Test
    fun impossibleValuesAreIgnored() {
        assertNull(parse("at 25:00").time)
        assertNull(parse("on 31 feb").date)
    }
}
