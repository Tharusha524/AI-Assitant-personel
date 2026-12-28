package com.lifepilot.feature.roboface

import com.lifepilot.agent.presence.Presence
import com.lifepilot.agent.presence.PresenceSnapshot
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * How the face moves at a moment in time: blinking, the mouth while speaking, eye glow and
 * breathing. Updated once per frame; the drawing only reads it. Plain Kotlin, so it is tested.
 */
class FaceMotion(private val random: Random = Random.Default) {
    /** 1 = eyes open, 0 = closed. */
    var eyesOpen = 1f
        private set
    /** 0 = closed, 1 = wide open. */
    var mouthOpen = 0f
        private set
    /** Eye glow strength, about 0.4..1.6. */
    var glow = 1f
        private set
    /** Slow breathing, -1..1. */
    var breath = 0f
        private set
    /** -1 sad, 0 calm, 1 smiling. */
    var smile = 0f
        private set
    /** Where the eyes look, -1 (left) to 1 (right). */
    var gaze = 0f
        private set
    /** Where the head is turned, about -1 (left) to 1 (right). */
    var turn = 0f
        private set
    /** Head tilt, about -1 (up) to 1 (down). */
    var nod = 0f
        private set
    /** Mic level, smoothed (0..1). */
    var level = 0f
        private set
    var presence = Presence.IDLE
        private set
    /** Seconds since the presence last changed (rings, scan line and moments start from it). */
    var sinceChange = 0f
        private set

    private var last = -1.0
    private var changedAt = 0.0
    private var nextBlink = 1.5
    private var blinkStart = -10.0
    private var doubleBlink = false
    private var nextLook = 2.0
    private var gazeTarget = 0f

    fun update(seconds: Double, snapshot: PresenceSnapshot) {
        val dt = if (last < 0) 0f else (seconds - last).toFloat().coerceIn(0f, 0.1f)
        last = seconds
        if (snapshot.presence != presence) {
            presence = snapshot.presence
            changedAt = seconds
        }
        sinceChange = (seconds - changedAt).toFloat()
        level = approach(level, snapshot.level.coerceIn(0f, 1f), 14f, dt)
        breath = sin(seconds * 2 * PI / BREATH_SECONDS).toFloat()

        // Blinks come every 2.5..6 s, sometimes two together; fewer while listening closely.
        if (seconds >= nextBlink) {
            blinkStart = seconds
            doubleBlink = random.nextFloat() < 0.2f
            val gap = if (presence == Presence.LISTENING) 4.0 else 2.5
            nextBlink = seconds + gap + random.nextDouble() * 3.5
        }
        val blink = blinkAmount((seconds - blinkStart).toFloat()) +
            if (doubleBlink) blinkAmount((seconds - blinkStart - 0.32).toFloat()) else 0f
        val baseOpen = when (presence) {
            Presence.HAPPY -> 0.8f // a smiling squint
            Presence.SORRY -> 0.75f
            Presence.THINKING -> 0.9f
            else -> 1f
        }
        eyesOpen = (baseOpen * (1f - blink.coerceIn(0f, 1f))).coerceIn(0f, 1f)

        // No sound level comes from the phone's voice, so the mouth follows a syllable-like
        // rhythm with short pauses between words.
        val target = if (presence == Presence.SPEAKING) speakingMouth(seconds) else 0f
        mouthOpen = approach(mouthOpen, target, if (target > mouthOpen) 22f else 14f, dt)

        val targetGlow = when (presence) {
            Presence.IDLE -> 0.85f + 0.1f * sin(seconds * 1.3).toFloat()
            Presence.LISTENING -> 1.05f + 0.5f * level
            Presence.THINKING -> 0.9f + 0.35f * (0.5f + 0.5f * sin(seconds * 6.0).toFloat())
            Presence.SPEAKING -> 1.1f + 0.25f * mouthOpen
            Presence.HAPPY -> 1.5f
            Presence.SORRY -> 0.5f
        }
        glow = approach(glow, targetGlow, 6f, dt)

        val targetSmile = when (presence) {
            Presence.HAPPY -> 1f
            Presence.SORRY -> -0.6f
            Presence.SPEAKING, Presence.IDLE -> 0.15f
            else -> 0f
        }
        smile = approach(smile, targetSmile, 5f, dt)

        // The eyes glance around now and then, quickly, like real eyes; they look straight
        // ahead while listening or speaking.
        if (seconds >= nextLook) {
            gazeTarget = when (presence) {
                Presence.LISTENING, Presence.SPEAKING -> 0f
                Presence.THINKING -> if (random.nextBoolean()) 0.8f else -0.8f
                else -> if (random.nextFloat() < 0.4f) 0f else random.nextFloat() * 1.6f - 0.8f
            }
            nextLook = seconds + 1.2 + random.nextDouble() * 2.8
        }
        if (presence == Presence.LISTENING || presence == Presence.SPEAKING) gazeTarget = 0f
        gaze = approach(gaze, gazeTarget, 25f, dt)

        // The head follows the eyes slowly, sways a little, and nods along while speaking.
        turn = approach(turn, 0.6f * gazeTarget + 0.4f * sin(seconds * 0.7).toFloat(), 2.5f, dt)
        val targetNod = when (presence) {
            Presence.SORRY -> 0.9f
            Presence.SPEAKING -> 0.5f * sin(seconds * 2.6).toFloat()
            else -> 0.3f * sin(seconds * 0.9).toFloat()
        }
        nod = approach(nod, targetNod, 4f, dt)
    }

    private fun speakingMouth(t: Double): Float {
        val syllable = 0.5 + 0.5 * sin(t * 2 * PI * 4.2) * (0.6 + 0.4 * sin(t * 2 * PI * 1.7 + 1.0))
        val pause = sin(t * 2 * PI * 0.45 + 0.5) > 0.82
        return if (pause) 0.05f else (0.15 + 0.85 * syllable).toFloat().coerceIn(0f, 1f)
    }

    /** A blink: closes in 70 ms, stays a moment, opens in 130 ms. */
    private fun blinkAmount(t: Float): Float = when {
        t < 0f -> 0f
        t < 0.07f -> t / 0.07f
        t < 0.1f -> 1f
        t < 0.23f -> 1f - (t - 0.1f) / 0.13f
        else -> 0f
    }

    private fun approach(current: Float, target: Float, rate: Float, dt: Float): Float =
        target + (current - target) * exp(-rate * dt)

    private companion object {
        const val BREATH_SECONDS = 4.2
    }
}
