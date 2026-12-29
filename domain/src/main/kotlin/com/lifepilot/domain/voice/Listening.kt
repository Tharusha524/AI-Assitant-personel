package com.lifepilot.domain.voice

import kotlinx.coroutines.flow.StateFlow
import kotlin.math.sqrt

/** Turns recorded speech (16 kHz mono, -1..1) into text on the phone, with no internet. */
interface Transcriber {
    suspend fun transcribe(samples: FloatArray, language: SpeechLanguage): TranscribeResult

    fun cancel()

    /** Speech is about to come: get ready in the background. */
    fun prepare() = Unit

    /** Whether a speech model is installed. */
    suspend fun hasModel(): Boolean
}

sealed interface TranscribeResult {
    data class Text(val text: String, val millis: Long) : TranscribeResult
    data object NoModel : TranscribeResult
    data object Cancelled : TranscribeResult
    data object Failed : TranscribeResult
}

/** What the microphone is doing; RoboFace (Phase 10.5) shows it too. */
sealed interface ListenState {
    data object Idle : ListenState

    /** [level] is 0..1 for a sound meter. */
    data class Listening(val level: Float, val millis: Long) : ListenState
    data object Transcribing : ListenState
}

sealed interface ListenResult {
    data class Heard(val text: String) : ListenResult
    /** Nothing was said, or nothing could be made out. */
    data object NothingHeard : ListenResult
    data object NoModel : ListenResult
    data object NoPermission : ListenResult
    /** Another app is using the microphone. */
    data object MicBusy : ListenResult
    data object Cancelled : ListenResult
    data object Failed : ListenResult
}

/** Records until the user stops talking (or taps [finish]) and returns the text. One at a time. */
interface VoiceInput {
    val state: StateFlow<ListenState>

    suspend fun listen(language: SpeechLanguage): ListenResult

    /** Stop recording now and write down what was said. */
    fun finish()

    /** Stop and throw the recording away. */
    fun cancel()
}

/**
 * Decides when the user has finished speaking, from the loudness of short audio frames:
 * after speech, a pause of [pauseMillis] ends it; with no speech at all it gives up after
 * [waitMillis]; it never records longer than [maxMillis].
 */
class EndOfSpeech(
    private val pauseMillis: Long = 1_000,
    private val waitMillis: Long = 7_000,
    private val maxMillis: Long = 30_000,
) {
    private var elapsed = 0L
    private var quietFor = 0L
    private var noise = Float.NaN
    var heardSpeech = false
        private set

    /** Feeds one frame of [millis] length; returns true when recording should stop. */
    fun add(rms: Float, millis: Long): Boolean {
        elapsed += millis
        // The room's noise level follows quiet frames, so a fan or traffic does not count as talking.
        noise = if (noise.isNaN()) rms else if (rms < noise * 2) noise * 0.95f + rms * 0.05f else noise
        val speaking = rms > SPEECH_FLOOR && rms > noise * 2.5f
        if (speaking) {
            heardSpeech = true
            quietFor = 0
        } else {
            quietFor += millis
        }
        return elapsed >= maxMillis ||
            (heardSpeech && quietFor >= pauseMillis) ||
            (!heardSpeech && elapsed >= waitMillis)
    }

    companion object {
        /** Quieter than this is never speech (about -46 dBFS). */
        const val SPEECH_FLOOR = 0.005f

        fun rms(samples: FloatArray, from: Int = 0, to: Int = samples.size): Float {
            if (to <= from) return 0f
            var sum = 0.0
            for (i in from until to) sum += samples[i] * samples[i]
            return sqrt(sum / (to - from)).toFloat()
        }

        /** 0..1 for a sound meter: speech is usually 0.01 to 0.3 RMS. */
        fun meter(rms: Float): Float = (sqrt(rms / 0.3f)).coerceIn(0f, 1f)
    }
}

/** Cleans what the speech model wrote. */
object Transcript {
    // Whisper writes sounds it heard as [BLANK_AUDIO], (music), *laughs* and so on.
    private val SOUND_NOTES = Regex("\\[[^\\]]*]|\\([^)]*\\)|\\*[^*]*\\*|♪+")

    // On silence or noise the model sometimes "hears" these words from its training videos.
    private val MADE_UP = setOf("you", "thank you for watching", "thanks for watching", "subtitles by the amara.org community", "bye")

    /** "Turn on, turn on,": what the model writes for plain noise, from the words it was told to expect. */
    private val EMPTY_COMMAND = Regex("(?:turn (?:on|off)[,. ]*)+", RegexOption.IGNORE_CASE)

    fun clean(raw: String): String = SOUND_NOTES.replace(raw, " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('-', ' ')
        .let { if (it.any { c -> c.isLetterOrDigit() }) it else "" }
        .let(::once)
        .let { if (EMPTY_COMMAND.matches(it)) "" else it }
        .let { if (it.lowercase().trimEnd('.', '!', ' ') in MADE_UP) "" else it }

    /**
     * The model sometimes writes a short sentence again and again ("mute the volume. mute the
     * volume. mute"), the last time cut off. Only the first one is kept. A part counts as a
     * sentence when it has two words or more and ends with a mark, so "very, very good" stays.
     */
    private fun once(text: String): String {
        val words = text.split(' ')
        val plain = words.map { w -> w.lowercase().filter { it.isLetterOrDigit() } }
        for (size in 2..words.size / 2) {
            if (words[size - 1].last() in ".!?," && plain.indices.all { plain[it] == plain[it % size] }) {
                return words.take(size).joinToString(" ").trimEnd(',')
            }
        }
        return text
    }
}
