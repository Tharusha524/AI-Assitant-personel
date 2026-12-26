package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinPolicyTest {

    @Test
    fun pinMustBeFourToEightDigits() {
        assertTrue(PinPolicy.isValid("1234".toCharArray()))
        assertTrue(PinPolicy.isValid("12345678".toCharArray()))
        assertFalse(PinPolicy.isValid("123".toCharArray()))
        assertFalse(PinPolicy.isValid("123456789".toCharArray()))
        assertFalse(PinPolicy.isValid("12a4".toCharArray()))
        assertFalse(PinPolicy.isValid("１２３４".toCharArray())) // full-width digits are not 0-9
    }

    @Test
    fun waitStartsAfterFiveWrongPinsAndDoubles() {
        assertEquals(0L, PinPolicy.waitSeconds(4))
        assertEquals(30L, PinPolicy.waitSeconds(5))
        assertEquals(60L, PinPolicy.waitSeconds(6))
        assertEquals(120L, PinPolicy.waitSeconds(7))
        assertEquals(3600L, PinPolicy.waitSeconds(50)) // capped at one hour
    }

    @Test
    fun locksOnStartAndAfterTheChosenTimeAway() {
        val settings = AppLockSettings(enabled = true, timeout = LockTimeout.ONE_MINUTE)
        assertTrue(PinPolicy.shouldLock(settings, backgroundSinceMillis = null, nowMillis = 0))
        assertFalse(PinPolicy.shouldLock(settings, backgroundSinceMillis = 1_000, nowMillis = 59_000))
        assertTrue(PinPolicy.shouldLock(settings, backgroundSinceMillis = 1_000, nowMillis = 61_000))
        // The clock went backwards: lock to be safe.
        assertTrue(PinPolicy.shouldLock(settings, backgroundSinceMillis = 10_000, nowMillis = 5_000))
        // "Immediately" locks after any time away.
        assertTrue(PinPolicy.shouldLock(settings.copy(timeout = LockTimeout.IMMEDIATELY), 1_000, 1_000))
    }

    @Test
    fun neverLocksWhenOff() {
        assertFalse(PinPolicy.shouldLock(AppLockSettings(enabled = false), null, 0))
    }
}
