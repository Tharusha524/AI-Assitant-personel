package com.lifepilot.domain.model

/** How long the app may stay in the background before it asks for the PIN again. */
enum class LockTimeout(val seconds: Long) {
    IMMEDIATELY(0),
    ONE_MINUTE(60),
    FIVE_MINUTES(5 * 60),
    FIFTEEN_MINUTES(15 * 60),
}

data class AppLockSettings(
    val enabled: Boolean = false,
    val biometric: Boolean = false,
    val timeout: LockTimeout = LockTimeout.IMMEDIATELY,
    val failedAttempts: Int = 0,
    /** Epoch ms until which no PIN is accepted, after too many wrong ones. */
    val lockedUntilMillis: Long = 0,
)

sealed interface PinCheck {
    data object Correct : PinCheck
    data class Wrong(val attemptsBeforeWait: Int) : PinCheck
    data class Wait(val untilMillis: Long) : PinCheck
}

/** The rules for the app lock PIN, kept here so they can be tested without a phone. */
object PinPolicy {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 8

    /** Wrong PINs allowed before the first wait. */
    const val FREE_ATTEMPTS = 5
    private const val FIRST_WAIT_SECONDS = 30L
    private const val MAX_WAIT_SECONDS = 60L * 60

    fun isValid(pin: CharArray): Boolean = pin.size in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    /** How long to wait after [failedAttempts] wrong PINs in a row: none, then 30 s, doubling to 1 h. */
    fun waitSeconds(failedAttempts: Int): Long {
        if (failedAttempts < FREE_ATTEMPTS) return 0
        val doublings = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(10)
        return (FIRST_WAIT_SECONDS shl doublings).coerceAtMost(MAX_WAIT_SECONDS)
    }

    /**
     * Whether coming back to the app needs the PIN. [backgroundSinceMillis] is null when the
     * app was not in the background (a fresh start always locks).
     */
    fun shouldLock(settings: AppLockSettings, backgroundSinceMillis: Long?, nowMillis: Long): Boolean {
        if (!settings.enabled) return false
        val since = backgroundSinceMillis ?: return true
        // A clock moved backwards counts as a long absence.
        val away = nowMillis - since
        return away < 0 || away >= settings.timeout.seconds * 1000
    }
}
