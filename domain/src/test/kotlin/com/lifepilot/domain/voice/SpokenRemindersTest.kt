package com.lifepilot.domain.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SpokenRemindersTest {
    private val on = RoboFaceSettings(speakReminders = true)
    private val noon = LocalTime.NOON
    private fun at(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test
    fun quietHoursRunPastMidnight() {
        assertTrue(on.isQuiet(at(22)))
        assertTrue(on.isQuiet(at(23, 59)))
        assertTrue(on.isQuiet(at(0)))
        assertTrue(on.isQuiet(at(6, 59)))
        assertFalse(on.isQuiet(at(7)))
        assertFalse(on.isQuiet(at(21, 59)))
    }

    @Test
    fun quietHoursInsideOneDayAndTurnedOff() {
        val nap = on.copy(quietFrom = at(13), quietUntil = at(14))
        assertTrue(nap.isQuiet(at(13, 30)))
        assertFalse(nap.isQuiet(at(14)))
        assertFalse(nap.isQuiet(at(23)))
        assertFalse(on.copy(quietHours = false).isQuiet(at(23)))
    }

    @Test
    fun speaksOnlyWhenTurnedOnAndNothingAsksForQuiet() {
        val free = PhoneQuiet()
        assertTrue(ReminderSpeech.allowed(on, noon, free))
        assertFalse("off by default", ReminderSpeech.allowed(RoboFaceSettings(), noon, free))
        assertFalse(ReminderSpeech.allowed(on, at(23), free))
        assertFalse(ReminderSpeech.allowed(on, noon, PhoneQuiet(silent = true)))
        assertFalse(ReminderSpeech.allowed(on, noon, PhoneQuiet(doNotDisturb = true)))
        assertFalse(ReminderSpeech.allowed(on, noon, PhoneQuiet(inCall = true)))
        assertFalse(ReminderSpeech.allowed(on, noon, PhoneQuiet(voiceBusy = true)))
    }

    @Test
    fun saysTheTitleUnlessTheAppIsLocked() {
        val task = SpokenReminder.Task("Pay the electricity bill")
        assertEquals("Reminder: Pay the electricity bill.", ReminderSpeech.text(task, hideDetails = false))
        assertEquals("You have a reminder.", ReminderSpeech.text(task, hideDetails = true))
        assertFalse("Run" in ReminderSpeech.text(SpokenReminder.Habit("Run"), hideDetails = true))
        assertEquals("Bedtime is in one minute.", ReminderSpeech.text(SpokenReminder.Bedtime(1), hideDetails = false))
    }

    @Test
    fun aVeryLongTitleIsCutBetweenWords() {
        val said = ReminderSpeech.text(SpokenReminder.Task("word ".repeat(80)), hideDetails = false)
        assertTrue(said.length < 140)
        assertTrue(said.endsWith("word."))
    }

    @Test
    fun namesAreCleaned() {
        assertEquals("Max Power", RoboFaceSettings.cleanName("  Max \n Power "))
        assertEquals("RoboFace", RoboFaceSettings.cleanName("   "))
        assertEquals(RoboFaceSettings.MAX_NAME, RoboFaceSettings.cleanName("x".repeat(50)).length)
    }
}
