package com.lifepilot.core.llm.whisper

import android.content.Context
import android.os.SystemClock
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.TranscribeResult
import com.lifepilot.domain.voice.Transcriber
import com.lifepilot.domain.voice.Transcript
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline speech recognition with whisper.cpp. The model is loaded on first use and taken out
 * of memory after a minute without use, so it does not sit next to the text model for long.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class WhisperTranscriber @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val models: SpeechModels,
) : Transcriber {
    /** One native call at a time. */
    private val thread = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + thread)
    private var handle = 0L
    private var loadedVersion = -1
    private var loadedPath: String? = null
    @Volatile private var running = 0L
    private var unloadJob: Job? = null

    override suspend fun hasModel(): Boolean = models.installed() != null

    override suspend fun transcribe(samples: FloatArray, language: SpeechLanguage): TranscribeResult = withContext(thread) {
        unloadJob?.cancel()
        load()?.let { return@withContext it }
        val started = SystemClock.elapsedRealtime()
        running = handle
        val bytes = try {
            WhisperNative.transcribe(handle, padded(samples), code(language), threads(), audioContext(samples.size), expected(language))
        } finally {
            running = 0L
            scheduleUnload()
        }
        when {
            bytes == null && cancelled -> TranscribeResult.Cancelled
            bytes == null -> TranscribeResult.Failed
            else -> TranscribeResult.Text(Transcript.clean(String(bytes, Charsets.UTF_8)), SystemClock.elapsedRealtime() - started)
        }.also { cancelled = false }
    }

    /** Loads the model while the user is still talking, so writing it down starts at once. */
    override fun prepare() {
        scope.launch {
            unloadJob?.cancel()
            load()
            scheduleUnload()
        }
    }

    /** Null when the model is ready, else why it is not. Only on [thread]. */
    private suspend fun load(): TranscribeResult? {
        val file = models.current() ?: return TranscribeResult.NoModel
        if (!WhisperNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)) return TranscribeResult.Failed
        if (handle == 0L || loadedPath != file.absolutePath || loadedVersion != models.version) {
            release()
            handle = WhisperNative.load(file.absolutePath)
            if (handle == 0L) return TranscribeResult.Failed
            loadedPath = file.absolutePath
            loadedVersion = models.version
        }
        return null
    }

    @Volatile private var cancelled = false

    override fun cancel() {
        val h = running
        if (h != 0L) {
            cancelled = true
            WhisperNative.cancel(h)
        }
    }

    private fun scheduleUnload() {
        unloadJob = scope.launch {
            delay(UNLOAD_AFTER_MS)
            release()
        }
    }

    private fun release() {
        if (handle != 0L) WhisperNative.free(handle)
        handle = 0L
        loadedPath = null
    }

    private fun code(language: SpeechLanguage) = when (language) {
        SpeechLanguage.ENGLISH -> "en"
        SpeechLanguage.SINHALA -> "si"
    }

    /** A plain list, not whole commands: on noise the model may repeat this, and that must not do anything. */
    private fun expected(language: SpeechLanguage): String? = when (language) {
        SpeechLanguage.ENGLISH -> EXPECTED_ENGLISH
        SpeechLanguage.SINHALA -> null
    }

    /** Five of eight cores: on the test phone faster than four, and steadier than six when other apps are busy. */
    private fun threads() = (Runtime.getRuntime().availableProcessors() * 5 / 8).coerceIn(2, 5)

    /**
     * Whisper always works on a 30-second window (1,500 steps). Short recordings use a smaller
     * window, which is several times faster; 0 keeps the full one for long recordings.
     */
    internal fun audioContext(samples: Int): Int {
        val seconds = samples / SAMPLE_RATE.toFloat()
        if (seconds >= 20f) return 0
        return (((seconds + 1.5f) * 50).toInt()).coerceIn(MIN_AUDIO_CTX, FULL_AUDIO_CTX)
    }

    /** whisper.cpp needs at least a second of audio; quiet is added at the end. */
    private fun padded(samples: FloatArray): FloatArray =
        if (samples.size >= SAMPLE_RATE + SAMPLE_RATE / 10) samples else samples.copyOf(SAMPLE_RATE + SAMPLE_RATE / 10)

    internal companion object {
        const val EXPECTED_ENGLISH = "Phone assistant. Words: flashlight, torch, turn on, turn off, alarm, timer, volume, WhatsApp, YouTube, remind me, tasks."
        const val SAMPLE_RATE = 16_000
        const val FULL_AUDIO_CTX = 1_500
        const val MIN_AUDIO_CTX = 256
        const val UNLOAD_AFTER_MS = 60_000L
    }
}
