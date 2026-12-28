package com.lifepilot.agent.presence

import com.lifepilot.domain.voice.ListenResult
import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.SpeakResult
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.VoiceInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PresenceFeedTest {
    private class FakeSpeaker : Speaker {
        override val state = MutableStateFlow<SpeakerState>(SpeakerState.Idle)
        override suspend fun speak(text: String, key: Long, language: SpeechLanguage, rate: Float) = SpeakResult.DONE
        override fun stop() = Unit
        override suspend fun supports(language: SpeechLanguage) = true
    }

    private class FakeVoiceInput : VoiceInput {
        override val state = MutableStateFlow<ListenState>(ListenState.Idle)
        override suspend fun listen(language: SpeechLanguage): ListenResult = ListenResult.Cancelled
        override fun finish() = Unit
        override fun cancel() = Unit
    }

    private val mood = AssistantMood()
    private val speaker = FakeSpeaker()
    private val voice = FakeVoiceInput()
    private val feed = PresenceFeed(mood, speaker, voice)

    private suspend fun now() = feed.state.first().presence

    @Test
    fun theMicrophoneWinsThenTheVoiceThenThinking() = runTest {
        assertEquals(Presence.IDLE, now())
        mood.started()
        assertEquals(Presence.THINKING, now())
        speaker.state.value = SpeakerState.Speaking(1)
        assertEquals(Presence.SPEAKING, now())
        voice.state.value = ListenState.Listening(level = 0.4f, millis = 500)
        assertEquals(PresenceSnapshot(Presence.LISTENING, 0.4f), feed.state.first())
        voice.state.value = ListenState.Transcribing
        assertEquals(Presence.THINKING, now())
    }

    @Test
    fun aDoneActionShowsAHappyMomentAndTwoAnswersKeepThinking() = runTest {
        mood.started()
        mood.started()
        mood.finished()
        assertEquals(Presence.THINKING, now())
        mood.finished(didSomething = true)
        assertEquals(Presence.HAPPY, now())
        mood.react(failed = true)
        assertEquals(Presence.SORRY, now())
    }
}
