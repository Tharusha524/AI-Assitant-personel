package com.lifepilot.data.security

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.datastore.SecurityPreferencesDataSource
import com.lifepilot.core.datastore.StoredLock
import com.lifepilot.domain.model.AppLockSettings
import com.lifepilot.domain.model.LockTimeout
import com.lifepilot.domain.model.PinCheck
import com.lifepilot.domain.model.PinPolicy
import com.lifepilot.domain.repository.AppLockRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class DefaultAppLockRepository @Inject constructor(
    private val store: SecurityPreferencesDataSource,
    private val time: TimeSource,
) : AppLockRepository {

    private val hasher = PinHasher()

    /** One PIN check at a time, so the wrong-PIN count cannot be raced. */
    private val mutex = Mutex()

    override val settings: Flow<AppLockSettings> = store.lock.map { it.toSettings() }

    override suspend fun setPin(pin: CharArray) {
        require(PinPolicy.isValid(pin)) { "PIN must be ${PinPolicy.MIN_LENGTH}-${PinPolicy.MAX_LENGTH} digits" }
        val hashed = withContext(Dispatchers.Default) { hasher.hash(pin) }
        store.update {
            it.copy(
                enabled = true, pinHash = hashed.hash, pinSalt = hashed.salt, pinIterations = hashed.iterations,
                failedAttempts = 0, lockedUntilMillis = 0,
            )
        }
    }

    override suspend fun checkPin(pin: CharArray): PinCheck = mutex.withLock {
        val stored = store.current()
        val now = time.now().toEpochMilli()
        if (stored.lockedUntilMillis > now) return@withLock PinCheck.Wait(stored.lockedUntilMillis)
        val hash = stored.pinHash
        val salt = stored.pinSalt
        val correct = hash != null && salt != null && withContext(Dispatchers.Default) {
            hasher.matches(pin, PinHasher.Hashed(hash, salt, stored.pinIterations))
        }
        if (correct) {
            store.update { it.copy(failedAttempts = 0, lockedUntilMillis = 0) }
            return@withLock PinCheck.Correct
        }
        val failed = stored.failedAttempts + 1
        val wait = PinPolicy.waitSeconds(failed)
        val until = if (wait > 0) now + wait * 1000 else 0L
        store.update { it.copy(failedAttempts = failed, lockedUntilMillis = until) }
        if (wait > 0) PinCheck.Wait(until) else PinCheck.Wrong(PinPolicy.FREE_ATTEMPTS - failed)
    }

    override suspend fun unlockedByBiometric() {
        store.update { it.copy(failedAttempts = 0, lockedUntilMillis = 0) }
    }

    override suspend fun setBiometric(enabled: Boolean) {
        store.update { it.copy(biometric = enabled) }
    }

    override suspend fun setTimeout(timeout: LockTimeout) {
        store.update { it.copy(timeout = timeout.name) }
    }

    override suspend fun disable() {
        store.clear()
    }

    private fun StoredLock.toSettings() = AppLockSettings(
        // A lock without a PIN hash could never be opened: treat it as off.
        enabled = enabled && pinHash != null,
        biometric = biometric,
        timeout = LockTimeout.entries.firstOrNull { it.name == timeout } ?: LockTimeout.IMMEDIATELY,
        failedAttempts = failedAttempts,
        lockedUntilMillis = lockedUntilMillis,
    )
}
