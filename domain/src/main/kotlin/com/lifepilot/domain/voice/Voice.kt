package com.lifepilot.domain.voice

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The language a piece of text is spoken in. Singlish is Sinhala in English letters, so it uses the English voice. */
enum class SpeechLanguage { ENGLISH, SINHALA }

/** What the phone's voice is doing. [Speaking.key] says which text, so a screen can show a Stop button on it. */
sealed interface SpeakerState {
    data object Idle : SpeakerState
    data class Speaking(val key: Long) : SpeakerState
}

enum class SpeakResult {
    DONE,
    STOPPED,
    /** The phone has no text-to-speech engine, or it failed to start. */
    NO_ENGINE,
    /** The engine has no voice for this language (for example, no Sinhala voice installed). */
    NO_VOICE,
    FAILED,
}

/**
 * Speaks text with a voice that is already on the phone (Android text-to-speech), so nothing is
 * downloaded or sent anywhere. One speaker for the whole app: the assistant, and later RoboFace.
 */
interface Speaker {
    val state: StateFlow<SpeakerState>

    /** Speaks [text] and returns when it has finished or was stopped. [key] identifies the text. */
    suspend fun speak(text: String, key: Long, language: SpeechLanguage, rate: Float = 1f): SpeakResult

    fun stop()

    /** Whether the phone can speak [language]; false while no engine is available. */
    suspend fun supports(language: SpeechLanguage): Boolean
}

/** User choices for voice. Kept small; RoboFace adds its own (name, quiet hours) in Phase 10.5. */
data class VoiceSettings(
    /** Read each new assistant reply aloud. */
    val speakReplies: Boolean = false,
    /** 1.0 is normal speed. */
    val speechRate: Float = 1f,
    /** The language the user speaks to the microphone in. Sinhala is experimental. */
    val listenLanguage: SpeechLanguage = SpeechLanguage.ENGLISH,
) {
    companion object {
        val RATE_CHOICES = listOf(0.8f, 1f, 1.25f)
    }
}

interface VoiceSettingsRepository {
    val settings: Flow<VoiceSettings>

    suspend fun setSpeakReplies(enabled: Boolean)
    suspend fun setSpeechRate(rate: Float)
    suspend fun setListenLanguage(language: SpeechLanguage)
}

/** Turns a written answer into something that sounds right when read aloud. */
object SpeechText {
    private val CODE_BLOCK = Regex("```.*?(```|$)", RegexOption.DOT_MATCHES_ALL)
    private val INLINE_CODE = Regex("`([^`\\n]*)`")
    private val CITATION = Regex("\\s*\\[\\d{1,2}]")
    private val LINK = Regex("https?://\\S+")
    private val MARKS = Regex("\\*\\*|__|(?m)^#{1,6}\\s+")
    private val BULLET = Regex("(?m)^\\s*(?:[-*•]|\\d+[.)])\\s+")
    private val SINHALA = Regex("[\\u0D80-\\u0DFF]")

    /**
     * Code blocks are not read out character by character; [codeNote] is said instead.
     * Citations like [1], links and Markdown marks are dropped; list items become sentences.
     */
    fun forSpeech(text: String, codeNote: String = codeNoteFor(languageOf(text))): String {
        var out = CODE_BLOCK.replace(text) { " $codeNote " }
        out = INLINE_CODE.replace(out) { it.groupValues[1] }
        out = CITATION.replace(out, "")
        out = LINK.replace(out, "")
        out = MARKS.replace(out, "")
        out = BULLET.replace(out, "")
        // A line without an ending gets a full stop, so the voice pauses between list items.
        out = out.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString(" ") { if (it.last() in ".!?:;…" || it.last() == '।') it else "$it." }
        return out.replace(Regex("\\s{2,}"), " ").replace(" .", ".").trim()
    }

    fun codeNoteFor(language: SpeechLanguage) = when (language) {
        SpeechLanguage.ENGLISH -> "The code is on the screen."
        SpeechLanguage.SINHALA -> "කේතය තිරයේ ඇත."
    }

    /** Sinhala letters mean the Sinhala voice; anything else (English, Singlish) the English voice. */
    fun languageOf(text: String): SpeechLanguage {
        val sinhala = SINHALA.findAll(text).count()
        val letters = text.count { it.isLetter() }
        return if (letters > 0 && sinhala * 3 >= letters) SpeechLanguage.SINHALA else SpeechLanguage.ENGLISH
    }

    /** Pieces no longer than [max] characters, cut between sentences where possible. */
    fun split(text: String, max: Int): List<String> {
        if (text.length <= max) return listOf(text).filter { it.isNotBlank() }
        val sentences = text.split(Regex("(?<=[.!?…])\\s+"))
        val out = mutableListOf<String>()
        val current = StringBuilder()
        for (sentence in sentences) {
            var s = sentence
            while (s.length > max) {
                if (current.isNotEmpty()) { out += current.toString(); current.clear() }
                val cut = s.lastIndexOf(' ', max).takeIf { it > max / 2 } ?: max
                out += s.substring(0, cut).trim()
                s = s.substring(cut).trim()
            }
            if (current.length + s.length + 1 > max) { out += current.toString(); current.clear() }
            if (current.isNotEmpty()) current.append(' ')
            current.append(s)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out.filter { it.isNotBlank() }
    }
}
