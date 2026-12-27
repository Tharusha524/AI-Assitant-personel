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
        val file = models.current() ?: return@withContext TranscribeResult.NoModel
        if (!WhisperNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)) return@withContext TranscribeResult.Failed
        if (handle == 0L || loadedPath != file.absolutePath || loadedVersion != models.version) {
            release()
            handle = WhisperNative.load(file.absolutePath)
            if (handle == 0L) return@withContext TranscribeResult.Failed
            loadedPath = file.absolutePath
            loadedVersion = models.version
        }
        val started = SystemClock.elapsedRealtime()
        running = handle
        val bytes = try {
            WhisperNative.transcribe(handle, padded(samples), code(language), threads(), audioContext(samples.size))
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

    /** Half the cores, 2 to 4: faster than all of them on phones with only small cores, and cooler. */
    private fun threads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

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

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val FULL_AUDIO_CTX = 1_500
        const val MIN_AUDIO_CTX = 256
        const val UNLOAD_AFTER_MS = 60_000L
    }
}
