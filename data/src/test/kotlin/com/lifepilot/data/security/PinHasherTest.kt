package com.lifepilot.data.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    private val hasher = PinHasher()

    @Test
    fun rightPinMatchesAndWrongPinDoesNot() {
        val stored = hasher.hash("2580".toCharArray(), iterations = 1_000)
        assertTrue(hasher.matches("2580".toCharArray(), stored))
        assertFalse(hasher.matches("2581".toCharArray(), stored))
        assertFalse(hasher.matches("25800".toCharArray(), stored))
    }

    @Test
    fun samePinGivesDifferentHashesAndNeverStoresThePin() {
        val a = hasher.hash("2580".toCharArray(), iterations = 1_000)
        val b = hasher.hash("2580".toCharArray(), iterations = 1_000)
        assertNotEquals(a.hash, b.hash) // random salt
        assertFalse(a.hash.contains("2580"))
    }

    @Test
    fun damagedStoredValuesNeverMatch() {
        val stored = hasher.hash("2580".toCharArray(), iterations = 1_000)
        assertFalse(hasher.matches("2580".toCharArray(), stored.copy(salt = "not base64!")))
        assertFalse(hasher.matches("2580".toCharArray(), stored.copy(iterations = 0)))
    }
}
