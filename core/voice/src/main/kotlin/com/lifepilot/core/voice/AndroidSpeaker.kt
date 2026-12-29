package com.lifepilot.core.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.lifepilot.domain.voice.MaleVoice
import com.lifepilot.domain.voice.SpeakResult
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.SpeechText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Speaks with a text-to-speech engine on the phone (Google's, else the default one), in a man's
 * voice ([MaleVoice]). The engine is started
 * on first use and kept; one text at a time, and a new text stops the one before it. Music
 * gets quieter while it speaks.
 */
@Singleton
class AndroidSpeaker @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : Speaker {
    private val _state = MutableStateFlow<SpeakerState>(SpeakerState.Idle)
    override val state: StateFlow<SpeakerState> = _state.asStateFlow()

    private val startLock = Mutex()
    private val speakLock = Mutex()
    private var engine: TextToSpeech? = null

    /** The text being spoken now: finishes with how it ended. */
    private val current = AtomicReference<Utterance?>(null)

    private class Utterance(val prefix: String, val last: String) {
        val result = CompletableDeferred<SpeakResult>()
    }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .build()

    override suspend fun speak(text: String, key: Long, language: SpeechLanguage, rate: Float): SpeakResult {
        stop()
        return speakLock.withLock {
            val tts = start() ?: return@withLock SpeakResult.NO_ENGINE
            if (!choose(tts, language)) return@withLock SpeakResult.NO_VOICE
            val pieces = SpeechText.split(text, MAX_PIECE)
            if (pieces.isEmpty()) return@withLock SpeakResult.DONE

            val prefix = "lp-$key-${System.nanoTime()}-"
            val utterance = Utterance(prefix, prefix + (pieces.size - 1))
            current.set(utterance)
            _state.value = SpeakerState.Speaking(key)
            audio?.requestAudioFocus(focus)
            try {
                tts.setSpeechRate(rate)
                pieces.forEachIndexed { i, piece ->
                    val queued = tts.speak(piece, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, prefix + i)
                    if (queued != TextToSpeech.SUCCESS) utterance.result.complete(SpeakResult.FAILED)
                }
                utterance.result.await()
            } finally {
                withContext(NonCancellable) {
                    if (!utterance.result.isCompleted) tts.stop()
                    current.compareAndSet(utterance, null)
                    audio?.abandonAudioFocusRequest(focus)
                    _state.value = SpeakerState.Idle
                }
            }
        }
    }

    override fun stop() {
        val utterance = current.getAndSet(null) ?: return
        engine?.stop()
        utterance.result.complete(SpeakResult.STOPPED)
    }

    override suspend fun supports(language: SpeechLanguage): Boolean {
        val tts = start() ?: return false
        if (language == SpeechLanguage.ENGLISH) warmUp(tts)
        return (language == SpeechLanguage.ENGLISH && maleVoice(tts) != null) ||
            locales(tts, language).any { tts.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
    }

    private var warm = false

    /** The first words take the engine several seconds. Said once without sound, they are not waited for later. */
    private fun warmUp(tts: TextToSpeech) {
        if (warm || !speakLock.tryLock()) return
        try {
            warm = true
            if (choose(tts, SpeechLanguage.ENGLISH)) {
                val silent = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0f) }
                tts.speak("OK.", TextToSpeech.QUEUE_FLUSH, silent, "lp-warm-up")
            }
        } finally {
            speakLock.unlock()
        }
    }

    /** A male voice if there is one, else the usual voice made deeper. */
    private fun choose(tts: TextToSpeech, language: SpeechLanguage): Boolean {
        if (language == SpeechLanguage.ENGLISH) {
            val male = maleVoice(tts)
            if (male != null && tts.setVoice(male) == TextToSpeech.SUCCESS) {
                tts.setPitch(1f)
                return true
            }
        }
        tts.setPitch(MaleVoice.DEEPER)
        return locales(tts, language).any { tts.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
    }

    private var male: Voice? = null

    private fun maleVoice(tts: TextToSpeech): Voice? = male ?: runCatching {
        val installed = tts.voices.orEmpty().filter {
            it.locale.language in ENGLISH && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }
        val name = MaleVoice.pick(installed.map { it.name })
        installed.firstOrNull { it.name == name }
    }.getOrNull()?.also { male = it }

    /** English: the engine's own English voice if it has one (it may be set to en-IN or en-GB), then US English. */
    private fun locales(tts: TextToSpeech, language: SpeechLanguage): List<Locale> = when (language) {
        SpeechLanguage.SINHALA -> listOf(Locale.Builder().setLanguage("si").setRegion("LK").build())
        SpeechLanguage.ENGLISH -> listOfNotNull(runCatching { tts.defaultVoice?.locale }.getOrNull()?.takeIf { it.language == "en" }, Locale.US)
    }

    /** Starts the engine once; null if the phone has none or it does not start in time. */
    private suspend fun start(): TextToSpeech? = startLock.withLock {
        engine?.let { return@withLock it }
        val ready = CompletableDeferred<Boolean>()
        val tts = withContext(Dispatchers.Main) { TextToSpeech(context, { status -> ready.complete(status == TextToSpeech.SUCCESS) }, GOOGLE_ENGINE) }
        val ok = withTimeoutOrNull(START_TIMEOUT_MS) { ready.await() } ?: false
        if (!ok) {
            tts.shutdown()
            return@withLock null
        }
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                val u = current.get() ?: return
                if (utteranceId == u.last) u.result.complete(SpeakResult.DONE)
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val u = current.get() ?: return
                if (utteranceId?.startsWith(u.prefix) == true) u.result.complete(SpeakResult.STOPPED)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val u = current.get() ?: return
                if (utteranceId?.startsWith(u.prefix) == true) u.result.complete(SpeakResult.FAILED)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                @Suppress("DEPRECATION")
                onError(utteranceId)
            }
        })
        engine = tts
        tts
    }

    private companion object {
        /** Below the engine's limit (TextToSpeech.getMaxSpeechInputLength() is 4,000). */
        const val MAX_PIECE = 3_000
        /** Has male voices that work offline; Android uses the phone's default engine when it is not there. */
        const val GOOGLE_ENGINE = "com.google.android.tts"
        val ENGLISH = setOf("en", "eng")
        const val START_TIMEOUT_MS = 20_000L
    }
}
