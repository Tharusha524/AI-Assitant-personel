package com.lifepilot.feature.roboface.bubble

import com.lifepilot.agent.presence.Presence

/**
 * How often the bubble is drawn, to save battery. While the assistant does something the face
 * moves smoothly. When idle it stands still, and only blinks and looks around for a moment
 * every [REST_MS]. Plain Kotlin, so it is tested.
 */
class BubblePace {
    private var movesUntil = 0.0

    /**
     * Milliseconds to the next frame; null to stay still until the presence changes. [calm]
     * (battery saver, or animations turned off) skips the small idle movements.
     */
    fun nextFrameIn(seconds: Double, presence: Presence, eyesOpen: Float, calm: Boolean): Long? {
        if (presence != Presence.IDLE) {
            movesUntil = seconds + SETTLE_SECONDS
            return FRAME_MS
        }
        // Never stops halfway through a blink.
        if (seconds < movesUntil || eyesOpen < 0.95f) return FRAME_MS
        if (calm) return null
        movesUntil = seconds + REST_MS / 1000.0 + LIFE_SECONDS
        return REST_MS
    }

    companion object {
        const val FRAME_MS = 33L
        const val REST_MS = 9_000L
        private const val SETTLE_SECONDS = 1.5
        private const val LIFE_SECONDS = 1.0
    }
}
