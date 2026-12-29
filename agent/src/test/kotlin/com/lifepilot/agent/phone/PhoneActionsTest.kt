package com.lifepilot.agent.phone

import com.lifepilot.agent.ActionOutcome
import com.lifepilot.agent.AgentAction
import com.lifepilot.agent.CommandParser
import com.lifepilot.agent.FixedTime
import com.lifepilot.agent.InputLanguage
import com.lifepilot.agent.TaskRange
import com.lifepilot.domain.phone.PhoneApp
import com.lifepilot.domain.phone.PhoneControl
import com.lifepilot.domain.phone.SettingsPage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class FakePhone : PhoneControl {
    val did = mutableListOf<String>()
    var works = true
    var level = 50
    private fun note(what: String): Boolean { if (works) did += what; return works }
    override suspend fun apps() = listOf("YouTube", "YouTube Music", "WhatsApp", "Camera", "Photos", "Instagram", "Play Store", "Google Maps", "Clock").map { PhoneApp(it, it) }
    override fun openApp(app: PhoneApp) = note("open ${app.label}")
    override fun setAlarm(time: LocalTime, days: Set<DayOfWeek>, label: String?) = note("alarm $time ${days.sorted().joinToString("") { it.name.take(2) }} $label")
    override fun startTimer(seconds: Int) = note("timer $seconds")
    override fun showClock(timers: Boolean) = note("clock $timers")
    override fun setFlashlight(on: Boolean) = note("light $on")
    override fun volume() = level
    override fun setVolume(percent: Int): Int? { if (!works) return null; level = percent; return percent }
    override fun openSettings(page: SettingsPage) = note("settings $page")
    override fun searchWeb(query: String) = note("google $query")
}

/** Goes through [CommandParser], as a real message does. It is Saturday 26 December 2026, 10:00. */
class PhoneActionsTest {
    private val phone = FakePhone()
    private val actions = PhoneActions(phone, FixedTime())

    private suspend fun say(text: String, language: InputLanguage = InputLanguage.ENGLISH): ActionOutcome {
        val action = CommandParser.parse(text) as? AgentAction.Phone ?: error("Not a phone command: $text -> ${CommandParser.parse(text)}")
        return actions.run(action.action, language)
    }

    private suspend fun check(vararg cases: Pair<String, String>) {
        for ((text, expected) in cases) {
            phone.did.clear()
            say(text)
            assertEquals(text, listOf(expected), phone.did)
        }
    }

    @Test
    fun opensApps() = runTest {
        check(
            "Open YouTube." to "open YouTube", "open you tube" to "open YouTube", "Can you open What's App?".removeSuffix("?") to "open WhatsApp",
            "please launch the camera app" to "open Camera", "open gallery" to "open Photos", "open instgram" to "open Instagram",
            "youtube eka open karanna" to "open YouTube", "WhatsApp arinna" to "open WhatsApp",
            "YouTube එක විවෘත කරන්න" to "open YouTube", "කැමරාව අරින්න" to "open Camera", "open maps" to "open Google Maps",
        )
        phone.did.clear()
        assertTrue(say("open my bank") is ActionOutcome.NotDone)
        assertTrue(phone.did.isEmpty())
    }

    @Test
    fun setsAlarms() = runTest {
        check(
            "Set an alarm for 6 AM" to "alarm 06:00  null", "set alarm for 6:30 a.m." to "alarm 06:30  null",
            "Set an alarm for 6." to "alarm 18:00  null", "set an alarm for six" to "alarm 18:00  null", "alarm 7 pm" to "alarm 19:00  null",
            "wake me up at 5 tomorrow morning" to "alarm 05:00  null", "set an alarm in 20 minutes" to "alarm 10:20  null",
            "set an alarm for 9 pm to take medicine" to "alarm 21:00  Take medicine",
            "set an alarm every day at 6 am" to "alarm 06:00 MOTUWETHFRSASU null", "set an alarm for 6 am on weekdays" to "alarm 06:00 MOTUWETHFR null",
            "set an alarm every Monday and Friday at 7 am" to "alarm 07:00 MOFR null", "set an alarm every morning at 6" to "alarm 06:00 MOTUWETHFRSASU null",
            "ude 6ta alarm ekak danna" to "alarm 06:00  null", "උදේ 6ට එලාම් එකක් තියන්න" to "alarm 06:00  null",
            "cancel my alarm" to "clock false", "turn off the alarm" to "clock false",
        )
    }

    @Test
    fun refusesAlarmsItWouldGetWrong() = runTest {
        for (text in listOf("set an alarm", "set an alarm for Tuesday at 6 am", "set an alarm for today at 8 am")) {
            assertTrue(text, say(text) is ActionOutcome.NotDone)
        }
        assertTrue(phone.did.isEmpty())
    }

    @Test
    fun startsTimers() = runTest {
        check(
            "Set a timer for 10 minutes." to "timer 600", "start a 5-minute timer" to "timer 300", "10 minute timer" to "timer 600",
            "set a timer for 1 hour and 30 minutes" to "timer 5400", "set a timer for half an hour" to "timer 1800",
            "set a timer for 1.5 hours" to "timer 5400", "set a timer for ninety seconds" to "timer 90",
            "vinadi 10ka timer ekak danna" to "timer 600", "විනාඩි 10ක ටයිමර් එකක් දාන්න" to "timer 600", "stop the timer" to "clock true",
        )
        phone.did.clear()
        assertTrue(say("set a timer") is ActionOutcome.NotDone)
        assertTrue(say("set a timer for 2 and a half minutes") is ActionOutcome.NotDone)
        assertTrue(phone.did.isEmpty())
        assertEquals(AgentAction.StartFocus(25), CommandParser.parse("start a focus timer"))
    }

    @Test
    fun switchesTheLight() = runTest {
        check(
            "Turn on the flashlight" to "light true", "turn the torch off please" to "light false", "Flash light on." to "light true",
            "torch eka on karanna" to "light true", "torch eka danna" to "light true", "torch eka niwanna" to "light false",
            "ටෝච් එක දාන්න" to "light true", "ටෝච් එක නිවන්න" to "light false",
        )
    }

    @Test
    fun wordsHeardWronglyStillWork() = runTest {
        // The first two are what the phone really wrote for "turn on the flash light".
        check("One glass light" to "light true", "One flash light." to "light true", "Turn on the black light." to "light true")
        phone.did.clear()
        for ((text, on) in listOf("Turn in the flashlight" to true, "Turn of the flashlight" to false)) {
            val ask = actions.ask((CommandParser.parse(text) as AgentAction.GuessedPhone).action, InputLanguage.ENGLISH) as ActionOutcome.NeedsConfirmation
            assertEquals("Did you mean: turn ${if (on) "on" else "off"} the flashlight?", ask.message)
        }
        assertTrue("asked, not done", phone.did.isEmpty())
        for (text in listOf("I lost my torch", "buy a torch", "is the flashlight on", "what is volume")) {
            assertTrue(text, CommandParser.parse(text) !is AgentAction.GuessedPhone)
        }
    }

    @Test
    fun changesTheVolume() = runTest {
        suspend fun after(text: String): Int { phone.level = 50; say(text); return phone.level }
        assertEquals(70, after("Volume up"))
        assertEquals(70, after("turn up the volume"))
        assertEquals(30, after("make it quieter"))
        assertEquals(30, after("sadde adu karanna"))
        assertEquals(70, after("සද්දය වැඩි කරන්න"))
        assertEquals(80, after("set the volume to 80%"))
        assertEquals(100, after("full volume"))
        assertEquals(0, after("mute the phone"))
        assertEquals(0, after("mute the volume."))
        assertEquals(0, after("turn off the sound"))
        phone.level = 0
        say("unmute")
        assertEquals(40, phone.level)
        phone.level = 95
        say("louder")
        assertEquals(100, phone.level)
    }

    @Test
    fun opensSettingsPages() = runTest {
        check(
            "open settings" to "settings MAIN", "Open Wi-Fi settings" to "settings WIFI", "bluetooth on" to "settings BLUETOOTH",
            "turn off mobile data" to "settings MOBILE_DATA", "open sound settings" to "settings SOUND", "wifi settings open karanna" to "settings WIFI",
            "turn on airplane mode" to "settings AIRPLANE", "open battery settings" to "settings BATTERY",
        )
        assertTrue(say("turn on wifi").message.contains("yourself"))
    }

    @Test
    fun otherSentencesAreLeftAlone() {
        for (text in listOf(
            "why does my flashlight turn off", "what is an alarm clock", "how do I turn on wifi", "what is bluetooth", "the volume of a cube",
            "wake me up when september ends", "how does a timer work", "turn on the music", "I like light", "tell me about time", "open source?",
        )) assertTrue("$text -> ${CommandParser.parse(text)}", CommandParser.parse(text) !is AgentAction.Phone)
        assertTrue(CommandParser.parse("remind me to set an alarm tomorrow") is AgentAction.CreateTask)
        assertTrue(CommandParser.parse("add task open YouTube") is AgentAction.CreateTask)
        assertEquals(AgentAction.ListTasks(TaskRange.TODAY), CommandParser.parse("open my tasks"))
    }

    @Test
    fun saysSoWhenThePhoneRefuses() = runTest {
        phone.works = false
        for (text in listOf("open youtube", "set an alarm for 6 am", "set a timer for 5 minutes", "torch on", "volume up", "open settings")) {
            assertTrue(text, say(text) is ActionOutcome.NotDone)
        }
    }

    @Test
    fun answersInTheUsersLanguage() = runTest {
        assertEquals("ටෝච් එක දැම්මා.", say("ටෝච් එක දාන්න", InputLanguage.SINHALA).message)
        assertEquals("I sent a 1 h 30 min timer to your Clock app.", say("set a timer for 90 minutes").message)
        assertEquals("I sent an alarm for tomorrow at 6:00 AM to your Clock app.", say("set an alarm for 6 am").message)
    }
}
