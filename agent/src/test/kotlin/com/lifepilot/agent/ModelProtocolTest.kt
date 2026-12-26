package com.lifepilot.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelProtocolTest {

    @Test
    fun parsesEveryActionType() {
        assertEquals(AgentAction.Reply("hi"), ModelProtocol.parse("""{"type":"reply","text":"hi"}"""))
        assertEquals(
            AgentAction.CreateTask("Gym", "heta ude 9ta", remind = true),
            ModelProtocol.parse("""{"type":"create_task","title":"Gym","when":"heta ude 9ta","remind":true}"""),
        )
        assertEquals(AgentAction.ListTasks(TaskRange.WEEK), ModelProtocol.parse("""{"type":"list_tasks","range":"week"}"""))
        assertEquals(AgentAction.StartFocus(30), ModelProtocol.parse("""{"type":"start_focus","minutes":30}"""))
        assertEquals(AgentAction.Forget("exam"), ModelProtocol.parse("""{"type":"forget","query":"exam"}"""))
    }

    @Test
    fun rejectsJunkAndEmptyFields() {
        assertNull(ModelProtocol.parse("hello"))
        assertNull(ModelProtocol.parse("""{"type":"delete_task","query":""}"""))
        assertNull(ModelProtocol.parse("""{"type":"launch_rockets"}"""))
    }

    @Test
    fun streamerReturnsReplyTextWithEscapesAcrossPieces() {
        val streamer = ModelProtocol.ReplyStreamer()
        val pieces = listOf("{\"type\":\"re", "ply\",\"text\":\"Line one\\", "nසිංහල \\u00e9 \\\"q\\\"", "\"}")
        val out = pieces.joinToString("") { streamer.feed(it) }
        assertEquals("Line one\nසිංහල é \"q\"", out)
        assertTrue(streamer.isReply)
    }

    @Test
    fun streamerStaysQuietForActions() {
        val streamer = ModelProtocol.ReplyStreamer()
        val out = streamer.feed("""{"type":"create_task","title":"x","when":"","remind":false}""")
        assertEquals("", out)
        assertFalse(streamer.isReply)
    }

    @Test
    fun languageDetection() {
        assertEquals(InputLanguage.SINHALA, LanguageDetector.detect("අද මගේ වැඩ මොනවාද?"))
        assertEquals(InputLanguage.SINGLISH, LanguageDetector.detect("Ada mage wada monawada?"))
        assertEquals(InputLanguage.SINGLISH, LanguageDetector.detect("mathak karanna"))
        assertEquals(InputLanguage.ENGLISH, LanguageDetector.detect("Create a reminder for tomorrow at 8 AM"))
        assertEquals(InputLanguage.ENGLISH, LanguageDetector.detect("Summarize my latest PDF"))
    }

    @Test
    fun textMatchPrefersTheClosestTitle() {
        val titles = listOf("Pay gym membership", "Gym", "Buy groceries")
        assertEquals(TextMatch.Result.One("Gym"), TextMatch.best("gym", titles) { it })
        assertEquals(TextMatch.Result.One("Buy groceries"), TextMatch.best("groceries", titles) { it })
        assertEquals(TextMatch.Result.None, TextMatch.best("dentist", titles) { it })
    }
}
