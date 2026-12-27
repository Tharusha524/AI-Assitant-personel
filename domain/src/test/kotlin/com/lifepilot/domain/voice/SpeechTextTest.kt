package com.lifepilot.domain.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {
    @Test
    fun codeCitationsLinksAndMarksAreNotReadOut() {
        val text = "Use **this** command [1]:\n```bash\ngit reset --soft HEAD~1\n```\nSee https://git-scm.com for more."
        assertEquals("Use this command: The code is on the screen. See for more.", SpeechText.forSpeech(text))
    }

    @Test
    fun inlineCodeKeepsItsWordsAndBulletsBecomeSentences() {
        val text = "Steps:\n- Run `git status`\n- Fix the files\n1. Commit"
        assertEquals("Steps: Run git status. Fix the files. Commit.", SpeechText.forSpeech(text))
    }

    @Test
    fun unfinishedCodeBlockIsStillHidden() {
        assertEquals("Try this: The code is on the screen.", SpeechText.forSpeech("Try this:\n```\nval x = 1"))
    }

    @Test
    fun sinhalaTextUsesTheSinhalaVoiceAndSinglishTheEnglishOne() {
        assertEquals(SpeechLanguage.SINHALA, SpeechText.languageOf("අද ඔබට කාර්යයන් 3ක් තිබේ."))
        assertEquals(SpeechLanguage.ENGLISH, SpeechText.languageOf("ada oyata wada 3k thiyenawa"))
        assertEquals(SpeechLanguage.ENGLISH, SpeechText.languageOf("You have 3 tasks today."))
        assertEquals(SpeechLanguage.ENGLISH, SpeechText.languageOf("123"))
    }

    @Test
    fun longTextIsSplitBetweenSentences() {
        val text = "One two three. Four five six. Seven eight nine."
        assertEquals(listOf("One two three.", "Four five six.", "Seven eight nine."), SpeechText.split(text, 17))
        assertEquals(listOf(text), SpeechText.split(text, 100))
        val long = "word ".repeat(30).trim()
        val parts = SpeechText.split(long, 40)
        assertTrue(parts.all { it.length <= 40 })
        assertEquals(long, parts.joinToString(" "))
        assertTrue(SpeechText.split("  ", 10).isEmpty())
    }
}
