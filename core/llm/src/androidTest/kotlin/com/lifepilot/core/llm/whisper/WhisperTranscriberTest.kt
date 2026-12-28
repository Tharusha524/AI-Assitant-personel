package com.lifepilot.core.llm.whisper

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.TranscribeResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Runs Whisper on the phone with speech made by the phone's own voice. Skipped unless the build
 * was given a model folder (-PwhisperTestModelDir); the model is copied into this test app only.
 */
@RunWith(AndroidJUnit4::class)
class WhisperTranscriberTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val models = SpeechModels(context)

    @Before
    fun copyModel() {
        val asset = context.assets.list("").orEmpty().firstOrNull { it.startsWith("ggml-") && it.endsWith(".bin") }
        assumeTrue("No Whisper model given to the test build", asset != null)
        val target = File(models.directory(), asset!!)
        if (!target.exists()) context.assets.open(asset).use { input -> target.outputStream().use { input.copyTo(it) } }
    }

    @Test
    fun spokenSentenceIsWrittenDown() = runBlocking {
        val transcriber = WhisperTranscriber(context, models)
        val sentence = "Remind me to call my mother tomorrow at six in the evening."
        val audio = speak(sentence)
        assertTrue("TTS gave no audio", audio.size > 16_000)

        // The first run includes loading the model.
        val first = transcriber.transcribe(audio, SpeechLanguage.ENGLISH) as TranscribeResult.Text
        val second = transcriber.transcribe(audio, SpeechLanguage.ENGLISH) as TranscribeResult.Text
        Log.i(TAG, "audio ${audio.size / 16} ms; first ${first.millis} ms (with loading), second ${second.millis} ms: \"${second.text}\"")
        val words = second.text.lowercase()
        listOf("remind", "call", "mother", "tomorrow", "evening").forEach { assertTrue("'$it' missing in \"${second.text}\"", it in words) }
        assertTrue("six missing in \"${second.text}\"", "six" in words || "6" in words)
    }

    @Test
    fun silenceGivesNoWords() = runBlocking {
        val transcriber = WhisperTranscriber(context, models)
        val result = transcriber.transcribe(FloatArray(16_000 * 2), SpeechLanguage.ENGLISH) as TranscribeResult.Text
        Log.i(TAG, "silence -> \"${result.text}\" in ${result.millis} ms")
        assertTrue("silence gave \"${result.text}\"", result.text.isEmpty())
    }

    /** Steady background noise at a quarter of the voice's loudness. At half, "Open YouTube" is still sometimes misheard. */
    @Test
    fun phoneCommandsAreHeardInANoisyRoom() = runBlocking {
        val transcriber = WhisperTranscriber(context, models)
        val random = java.util.Random(1)
        for (command in listOf("Turn on the flashlight", "Open YouTube", "Volume up")) {
            val clean = speak(command)
            val loudness = kotlin.math.sqrt(clean.sumOf { it.toDouble() * it } / clean.size).toFloat()
            val noisy = FloatArray(clean.size + 16_000) { i -> clean.getOrElse(i - 2_000) { 0f } + random.nextGaussian().toFloat() * loudness * 0.25f }
            val heard = transcriber.transcribe(noisy, SpeechLanguage.ENGLISH) as TranscribeResult.Text
            Log.i(TAG, "\"$command\" -> \"${heard.text}\" in ${heard.millis} ms")
            assertEquals(command.lowercase(), heard.text.lowercase().trimEnd('.'))
        }
    }

    /** Speaks [text] into a WAV file with the phone's voice and returns it as 16 kHz samples. */
    private fun speak(text: String): FloatArray {
        val ready = CountDownLatch(1)
        var ok = false
        lateinit var tts: TextToSpeech
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            tts = TextToSpeech(context) { status -> ok = status == TextToSpeech.SUCCESS; ready.countDown() }
        }
        assertTrue(ready.await(10, TimeUnit.SECONDS) && ok)
        tts.language = Locale.US
        val file = File(context.cacheDir, "speech.wav")
        val done = CountDownLatch(1)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = done.countDown()
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = done.countDown()
        })
        tts.synthesizeToFile(text, null, file, "test")
        assertTrue(done.await(20, TimeUnit.SECONDS))
        tts.shutdown()
        return readWav(file.readBytes())
    }

    /** 16-bit PCM WAV (any rate, mono) to 16 kHz floats. */
    private fun readWav(bytes: ByteArray): FloatArray {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var rate = 16_000
        var channels = 1
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val size = buf.getInt(pos + 4)
            if (id == "fmt ") {
                channels = buf.getShort(pos + 10).toInt()
                rate = buf.getInt(pos + 12)
            }
            if (id == "data") {
                val start = pos + 8
                val count = minOf(size, bytes.size - start) / 2 / channels
                val samples = FloatArray(count) { buf.getShort(start + it * 2 * channels) / 32768f }
                return resample(samples, rate)
            }
            pos += 8 + size + (size and 1)
        }
        return FloatArray(0)
    }

    private fun resample(input: FloatArray, rate: Int): FloatArray {
        if (rate == 16_000) return input
        val out = FloatArray((input.size.toLong() * 16_000 / rate).toInt())
        for (i in out.indices) {
            val x = i * rate / 16_000.0
            val j = x.toInt().coerceAtMost(input.size - 2)
            val f = (x - j).toFloat()
            out[i] = input[j] * (1 - f) + input[j + 1] * f
        }
        return out
    }

    private companion object {
        const val TAG = "WhisperTest"
    }
}
