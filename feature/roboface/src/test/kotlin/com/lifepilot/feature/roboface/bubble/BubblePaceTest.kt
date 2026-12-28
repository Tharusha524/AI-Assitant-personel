package com.lifepilot.feature.roboface.bubble

import com.lifepilot.agent.presence.Presence
import com.lifepilot.agent.presence.PresenceSnapshot
import com.lifepilot.feature.roboface.FaceMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BubblePaceTest {
    @Test
    fun movesSmoothlyWhileTheAssistantIsBusyThenSettles() {
        val pace = BubblePace()
        for (p in Presence.entries - Presence.IDLE) assertEquals(BubblePace.FRAME_MS, pace.nextFrameIn(10.0, p, 1f, calm = true))
        assertEquals("the smile fades first", BubblePace.FRAME_MS, pace.nextFrameIn(11.0, Presence.IDLE, 1f, calm = true))
        assertNull(pace.nextFrameIn(12.0, Presence.IDLE, 1f, calm = true))
    }

    @Test
    fun neverRestsWithTheEyesClosed() {
        assertEquals(BubblePace.FRAME_MS, BubblePace().nextFrameIn(50.0, Presence.IDLE, 0.2f, calm = true))
    }

    /** One idle hour with the real face: few frames, but it still blinks. */
    @Test
    fun idleDrawsLittleAndStillBlinks() {
        val pace = BubblePace()
        val motion = FaceMotion(Random(3))
        val idle = PresenceSnapshot(Presence.IDLE)
        var seconds = 0.0
        var frames = 0
        var blinks = 0
        var open = true
        while (seconds < 3600) {
            motion.update(seconds, idle)
            frames++
            if (open && motion.eyesOpen < 0.5f) blinks++
            open = motion.eyesOpen >= 0.5f
            seconds += pace.nextFrameIn(seconds, Presence.IDLE, motion.eyesOpen, calm = false)!! / 1000.0
        }
        assertTrue("$frames frames", frames < 3600 * 4)
        assertTrue("$blinks blinks", blinks > 300)
    }
}
