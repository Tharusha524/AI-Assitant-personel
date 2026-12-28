package com.lifepilot.domain.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubblePlaceTest {
    @Test
    fun goesToTheNearerEdgeAndKeepsItsHeight() {
        val left = BubblePlace.dropped(x = 300, y = 950, areaWidth = 1000, areaHeight = 2000, size = 100)
        assertFalse(left.rightSide)
        assertEquals(0, left.x(1000, 100))
        assertEquals(950, left.y(2000, 100))

        val right = BubblePlace.dropped(x = 460, y = 0, areaWidth = 1000, areaHeight = 2000, size = 100)
        assertTrue(right.rightSide)
        assertEquals(900, right.x(1000, 100))
        assertEquals(0, right.y(2000, 100))
    }

    @Test
    fun staysOnTheScreenWhateverHappens() {
        val below = BubblePlace.dropped(x = 5000, y = 9000, areaWidth = 1000, areaHeight = 2000, size = 100)
        assertEquals(1900, below.y(2000, 100))
        // The phone was turned: the same place on a short, wide screen.
        assertEquals(1900, below.x(2000, 100))
        assertEquals(900, below.y(1000, 100))
        assertEquals(0f, BubblePlace.dropped(0, -50, 1000, 2000, 100).height)
        assertEquals("no room at all", 0, below.y(50, 100))
        assertEquals("a bad saved value", 1900, BubblePlace(height = 7f).y(2000, 100))
    }

    @Test
    fun touchesTheRemoveCircleOnlyWhenOverIt() {
        assertTrue(BubblePlace.touches(450, 1800, 100, 440, 1790, 120))
        assertFalse(BubblePlace.touches(450, 1500, 100, 440, 1790, 120))
        assertFalse(BubblePlace.touches(0, 1790, 100, 440, 1790, 120))
    }
}
