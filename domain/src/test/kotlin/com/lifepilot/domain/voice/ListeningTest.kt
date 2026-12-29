package com.lifepilot.domain.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningTest {
    private fun EndOfSpeech.feed(rms: Float, frames: Int): Boolean {
        var stop = false
        repeat(frames) { stop = add(rms, 100) || stop }
        return stop
    }

    @Test
    fun aPauseAfterSpeechEndsTheRecording() {
        val end = EndOfSpeech()
        assertFalse(end.feed(0.001f, 5)) // quiet room
        assertFalse(end.feed(0.05f, 20)) // two seconds of talking
        assertTrue(end.heardSpeech)
        assertFalse(end.feed(0.001f, 9)) // a short pause in the middle of a sentence
        assertFalse(end.feed(0.05f, 5))
        assertTrue(end.feed(0.001f, 10)) // 1 s of quiet: finished
    }

    @Test
    fun withNoSpeechItGivesUp() {
        val end = EndOfSpeech()
        assertFalse(end.feed(0.002f, 60))
        assertTrue(end.feed(0.002f, 10))
        assertFalse(end.heardSpeech)
    }

    @Test
    fun steadyNoiseIsNotSpeech() {
        val end = EndOfSpeech()
        // A fan: loud but steady. Not speech, so it stops at the wait limit.
        assertTrue(end.feed(0.02f, 70))
        assertFalse(end.heardSpeech)
    }

    @Test
    fun recordingNeverPassesTheLimit() {
        val end = EndOfSpeech(maxMillis = 3_000)
        assertFalse(end.feed(0.001f, 1))
        assertTrue(end.feed(0.1f, 29) || end.feed(0.1f, 1))
    }

    @Test
    fun loudnessAndMeter() {
        assertEquals(0.5f, EndOfSpeech.rms(floatArrayOf(0.5f, -0.5f, 0.5f, -0.5f)), 1e-6f)
        assertEquals(0f, EndOfSpeech.rms(FloatArray(0)))
        assertEquals(1f, EndOfSpeech.meter(0.5f))
        assertEquals(0f, EndOfSpeech.meter(0f))
    }

    @Test
    fun soundNotesAreRemovedFromTranscripts() {
        assertEquals("Remind me to call Amma at six.", Transcript.clean(" Remind me to call Amma at six."))
        assertEquals("", Transcript.clean(" [BLANK_AUDIO]"))
        assertEquals("", Transcript.clean("(music) ♪♪"))
        assertEquals("Add milk to my list.", Transcript.clean("*coughs* Add milk to my list. [Music]"))
        assertEquals("අද මගේ වැඩ මොනවාද?", Transcript.clean(" අද මගේ වැඩ මොනවාද?"))
        assertEquals("", Transcript.clean(" you"))
        assertEquals("", Transcript.clean(" Turn on, turn on, turn on,"))
        assertEquals("Turn on the flashlight.", Transcript.clean(" Turn on the flashlight. Turn on the flashlight."))
        // Both really written by the phone for a command said once.
        assertEquals("Turn on the flashlight", Transcript.clean("Turn on the flashlight, turn on the flashlight,"))
        assertEquals("mute the volume.", Transcript.clean("mute the volume. ".repeat(11) + "mute"))
        assertEquals("It is very, very good.", Transcript.clean("It is very, very good."))
        assertEquals("Call John, call Mary.", Transcript.clean("Call John, call Mary."))
        assertEquals("", Transcript.clean(" Thanks for watching!"))
        assertEquals("Thank you, that is all.", Transcript.clean("Thank you, that is all."))
    }
}
