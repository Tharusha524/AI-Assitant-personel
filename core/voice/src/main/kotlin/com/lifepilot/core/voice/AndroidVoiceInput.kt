package com.lifepilot.core.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.lifepilot.domain.voice.EndOfSpeech
import com.lifepilot.domain.voice.ListenResult
import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.TranscribeResult
import com.lifepilot.domain.voice.Transcriber
import com.lifepilot.domain.voice.VoiceInput
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Records from the microphone only while the user is talking to the app (after a tap), then
 * writes it down with the offline speech model. The audio stays in memory and is never saved.
 */
@Singleton
class AndroidVoiceInput @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val transcriber: Transcriber,
    private val speaker: Speaker,
) : VoiceInput {
    private val _state = MutableStateFlow<ListenState>(ListenState.Idle)
    override val state: StateFlow<ListenState> = _state.asStateFlow()

    private val busy = Mutex()
    @Volatile private var finishRequested = false
    @Volatile private var cancelRequested = false

    override suspend fun listen(language: SpeechLanguage): ListenResult {
        if (!busy.tryLock()) return ListenResult.Failed
        try {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return ListenResult.NoPermission
            if (!transcriber.hasModel()) return ListenResult.NoModel
            // The app must not hear itself.
            speaker.stop()
            finishRequested = false
            cancelRequested = false

            transcriber.prepare()
            val audio = record() ?: return ListenResult.MicBusy
            if (cancelRequested) return ListenResult.Cancelled
            if (!audio.heardSpeech) return ListenResult.NothingHeard

            _state.value = ListenState.Transcribing
            return when (val result = transcriber.transcribe(audio.samples, language)) {
                is TranscribeResult.Text -> if (result.text.isBlank()) ListenResult.NothingHeard else ListenResult.Heard(result.text)
                TranscribeResult.NoModel -> ListenResult.NoModel
                TranscribeResult.Cancelled -> ListenResult.Cancelled
                TranscribeResult.Failed -> ListenResult.Failed
            }
        } finally {
            _state.value = ListenState.Idle
            busy.unlock()
        }
    }

    override fun finish() {
        finishRequested = true
    }

    override fun cancel() {
        cancelRequested = true
        transcriber.cancel()
    }

    private class Recording(val samples: FloatArray, val heardSpeech: Boolean)

    /** Records until a pause after speech, a tap on finish or cancel; null if the microphone is busy. */
    @SuppressLint("MissingPermission") // checked in listen()
    private suspend fun record(): Recording? = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        if (minBuffer <= 0) return@withContext null
        val recorder = try {
            AudioRecord(
                // Tuned for talking to a phone: echo and noise handling where the phone has it.
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_FLOAT,
                maxOf(minBuffer, FRAME * 4 * 4),
            )
        } catch (_: Exception) {
            return@withContext null
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext null
        }
        val end = EndOfSpeech()
        var samples = FloatArray(SAMPLE_RATE * 5)
        var size = 0
        val frame = FloatArray(FRAME)
        try {
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) return@withContext null
            _state.value = ListenState.Listening(0f, 0)
            while (!finishRequested && !cancelRequested) {
                coroutineContext.ensureActive()
                val n = recorder.read(frame, 0, FRAME, AudioRecord.READ_BLOCKING)
                if (n <= 0) break
                if (size + n > samples.size) samples = samples.copyOf(samples.size * 2)
                frame.copyInto(samples, size, 0, n)
                size += n
                val rms = EndOfSpeech.rms(frame, 0, n)
                val millis = size * 1000L / SAMPLE_RATE
                _state.value = ListenState.Listening(EndOfSpeech.meter(rms), millis)
                if (end.add(rms, n * 1000L / SAMPLE_RATE)) break
            }
        } finally {
            withContext(NonCancellable) {
                runCatching { recorder.stop() }
                recorder.release()
            }
        }
        Recording(samples.copyOf(size), end.heardSpeech || (finishRequested && size > SAMPLE_RATE / 2))
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        /** 100 ms of audio. */
        const val FRAME = SAMPLE_RATE / 10
    }
}
