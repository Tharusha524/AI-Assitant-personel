package com.lifepilot.core.voice

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lifepilot.domain.voice.SpeakResult
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechLanguage
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a real phone with its own text-to-speech engine. Speaks quietly for a moment. */
@RunWith(AndroidJUnit4::class)
class AndroidSpeakerTest {
    private val speaker = AndroidSpeaker(InstrumentationRegistry.getInstrumentation().targetContext)

    @Test
    fun englishIsSupportedAndShortTextFinishes() = runBlocking {
        assertTrue(speaker.supports(SpeechLanguage.ENGLISH))
        val result = withTimeout(20_000) { speaker.speak("Test.", key = 1, language = SpeechLanguage.ENGLISH, rate = 1.5f) }
        assertEquals(SpeakResult.DONE, result)
        assertEquals(SpeakerState.Idle, speaker.state.value)
    }

    /** Once warmed up, a short answer is not kept waiting. */
    @Test
    fun aWarmVoiceAnswersSoon() = runBlocking {
        speaker.supports(SpeechLanguage.ENGLISH)
        delay(12_000)
        val started = SystemClock.elapsedRealtime()
        assertEquals(SpeakResult.DONE, withTimeout(20_000) { speaker.speak("OK.", 3, SpeechLanguage.ENGLISH) })
        val took = SystemClock.elapsedRealtime() - started
        Log.i("SpeakerTest", "\"OK.\" said in $took ms")
        assertTrue("took $took ms", took < 4_000)
    }

    @Test
    fun stopEndsSpeakingAtOnce() = runBlocking {
        val speaking = async { speaker.speak("This is a long sentence that would take several seconds to say out loud. ".repeat(3), 7, SpeechLanguage.ENGLISH) }
        withTimeout(10_000) { speaker.state.first { it == SpeakerState.Speaking(7) } }
        delay(300)
        speaker.stop()
        assertEquals(SpeakResult.STOPPED, withTimeout(5_000) { speaking.await() })
        assertEquals(SpeakerState.Idle, speaker.state.value)
    }

    @Test
    fun aNewTextStopsTheOneBefore() = runBlocking {
        val first = async { speaker.speak("One long sentence that keeps going for a while so it can be cut off. ".repeat(3), 1, SpeechLanguage.ENGLISH) }
        withTimeout(10_000) { speaker.state.first { it == SpeakerState.Speaking(1) } }
        val second = withTimeout(20_000) { speaker.speak("Done.", 2, SpeechLanguage.ENGLISH, rate = 1.5f) }
        assertEquals(SpeakResult.STOPPED, first.await())
        assertEquals(SpeakResult.DONE, second)
    }
}
