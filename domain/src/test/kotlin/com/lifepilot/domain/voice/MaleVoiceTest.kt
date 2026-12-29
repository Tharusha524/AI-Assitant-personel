package com.lifepilot.domain.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MaleVoiceTest {
    @Test
    fun picksTheBestMaleVoiceThatIsInstalled() {
        assertEquals("en-us-x-tpd-local", MaleVoice.pick(listOf("en-US-language", "en-us-x-iob-local", "en-us-x-iol-local", "en-us-x-tpd-local")))
        assertEquals("en-gb-x-rjs-local", MaleVoice.pick(listOf("en-gb-x-gba-local", "en-gb-x-rjs-local")))
        assertEquals("en-US-SMTm00", MaleVoice.pick(listOf("en-US-SMTf00", "en-US-SMTm00")))
    }

    @Test
    fun saysWhenThereIsNone() {
        assertNull(MaleVoice.pick(listOf("en-GB-SMTf00", "en-US-SMTf00", "en-us-x-sfg-local")))
        assertNull(MaleVoice.pick(emptyList()))
    }
}
