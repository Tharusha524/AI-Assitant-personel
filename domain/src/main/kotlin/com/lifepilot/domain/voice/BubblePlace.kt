package com.lifepilot.domain.voice

/**
 * Where the floating bubble rests: always against the left or right edge, [height] of the way
 * down (0 = top, 1 = bottom). Kept as a fraction, so it still fits after the phone is turned.
 */
data class BubblePlace(val rightSide: Boolean = true, val height: Float = 0.3f) {
    fun x(areaWidth: Int, size: Int): Int = if (rightSide) (areaWidth - size).coerceAtLeast(0) else 0

    fun y(areaHeight: Int, size: Int): Int = (height.coerceIn(0f, 1f) * (areaHeight - size).coerceAtLeast(0)).toInt()

    companion object {
        /** The resting place after letting go with the bubble's top left corner at [x], [y]: the nearer edge. */
        fun dropped(x: Int, y: Int, areaWidth: Int, areaHeight: Int, size: Int): BubblePlace {
            val room = areaHeight - size
            return BubblePlace(
                rightSide = x + size / 2f >= areaWidth / 2f,
                height = if (room <= 0) 0f else (y / room.toFloat()).coerceIn(0f, 1f),
            )
        }

        /** Whether two circles of [size] and [otherSize], given by their corners, are close enough to count as touching. */
        fun touches(x: Int, y: Int, size: Int, otherX: Int, otherY: Int, otherSize: Int): Boolean {
            val dx = (x + size / 2f) - (otherX + otherSize / 2f)
            val dy = (y + size / 2f) - (otherY + otherSize / 2f)
            val reach = (size + otherSize) / 2f
            return dx * dx + dy * dy <= reach * reach
        }
    }
}
