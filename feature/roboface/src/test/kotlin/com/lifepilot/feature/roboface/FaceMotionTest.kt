package com.lifepilot.feature.roboface

import com.lifepilot.agent.presence.Presence
import com.lifepilot.agent.presence.PresenceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FaceMotionTest {

    private fun run(motion: FaceMotion, from: Double, to: Double, presence: Presence, each: (Double) -> Unit = {}) {
        var t = from
        while (t <= to) {
            motion.update(t, PresenceSnapshot(presence))
            each(t)
            t += 1.0 / 60
        }
    }

    @Test
    fun theMouthMovesOnlyWhileSpeaking() {
        val motion = FaceMotion(Random(1))
        var most = 0f
        run(motion, 0.0, 3.0, Presence.IDLE) { most = maxOf(most, motion.mouthOpen) }
        assertEquals(0f, most, 0.001f)
        var opened = 0f
        var closed = 1f
        run(motion, 3.0, 6.0, Presence.SPEAKING) {
            opened = maxOf(opened, motion.mouthOpen)
            if (it > 3.5) closed = minOf(closed, motion.mouthOpen)
        }
        assertTrue("opens wide: $opened", opened > 0.7f)
        assertTrue("closes between syllables: $closed", closed < 0.3f)
        run(motion, 6.0, 7.0, Presence.IDLE)
        assertTrue(motion.mouthOpen < 0.01f)
    }

    @Test
    fun theEyesBlinkNowAndThen() {
        val motion = FaceMotion(Random(2))
        var blinks = 0
        var shut = false
        run(motion, 0.0, 30.0, Presence.IDLE) {
            if (!shut && motion.eyesOpen < 0.2f) blinks++
            shut = motion.eyesOpen < 0.2f
        }
        assertTrue("blinks in 30 s: $blinks", blinks in 4..16)
    }

    @Test
    fun theEyesGlowBrighterWhenHappyThanSorry() {
        val happy = FaceMotion(Random(3)).also { run(it, 0.0, 1.5, Presence.HAPPY) }
        val sorry = FaceMotion(Random(3)).also { run(it, 0.0, 1.5, Presence.SORRY) }
        assertTrue(happy.glow > 1.3f && sorry.glow < 0.7f)
    }
}
