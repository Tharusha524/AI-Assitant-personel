package com.lifepilot.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hashes the app lock PIN with PBKDF2-HMAC-SHA256 and a random salt (platform crypto only).
 * A short PIN is guessable however slow the hash is, so the real protection is the wait after
 * wrong PINs and Android's private app storage; the hash keeps the PIN itself out of storage.
 */
internal class PinHasher(private val random: SecureRandom = SecureRandom()) {

    data class Hashed(val hash: String, val salt: String, val iterations: Int)

    fun hash(pin: CharArray, iterations: Int = ITERATIONS): Hashed {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return Hashed(b64(derive(pin, salt, iterations)), b64(salt), iterations)
    }

    fun matches(pin: CharArray, stored: Hashed): Boolean {
        val salt = runCatching { Base64.getDecoder().decode(stored.salt) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(stored.hash) }.getOrNull() ?: return false
        if (stored.iterations <= 0) return false
        // Constant-time comparison.
        return MessageDigest.isEqual(derive(pin, salt, stored.iterations), expected)
    }

    private fun derive(pin: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin, salt, iterations, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    companion object {
        /** About 0.4 s on a budget phone, so unlocking stays quick. */
        const val ITERATIONS = 20_000
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
    }
}
