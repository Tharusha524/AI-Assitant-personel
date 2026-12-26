package com.lifepilot.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** The DataStore for app lock settings, kept apart so backups never include them. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SecurityStore

/** What is stored for the app lock. The PIN itself is never stored, only its hash. */
data class StoredLock(
    val enabled: Boolean = false,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val pinIterations: Int = 0,
    val biometric: Boolean = false,
    val timeout: String? = null,
    val failedAttempts: Int = 0,
    val lockedUntilMillis: Long = 0,
)

@Singleton
class SecurityPreferencesDataSource @Inject constructor(
    @param:SecurityStore private val dataStore: DataStore<Preferences>,
) {
    val lock: Flow<StoredLock> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toStoredLock() }
        .distinctUntilChanged()

    suspend fun current(): StoredLock = lock.first()

    suspend fun update(transform: (StoredLock) -> StoredLock) {
        dataStore.edit { stored ->
            val next = transform(stored.toStoredLock())
            stored[ENABLED] = next.enabled
            stored.putOrRemove(PIN_HASH, next.pinHash)
            stored.putOrRemove(PIN_SALT, next.pinSalt)
            stored[PIN_ITERATIONS] = next.pinIterations
            stored[BIOMETRIC] = next.biometric
            stored.putOrRemove(TIMEOUT, next.timeout)
            stored[FAILED] = next.failedAttempts
            stored[LOCKED_UNTIL] = next.lockedUntilMillis
        }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private fun Preferences.toStoredLock() = StoredLock(
        enabled = this[ENABLED] ?: false,
        pinHash = this[PIN_HASH],
        pinSalt = this[PIN_SALT],
        pinIterations = this[PIN_ITERATIONS] ?: 0,
        biometric = this[BIOMETRIC] ?: false,
        timeout = this[TIMEOUT],
        failedAttempts = this[FAILED] ?: 0,
        lockedUntilMillis = this[LOCKED_UNTIL] ?: 0,
    )

    private fun <T> androidx.datastore.preferences.core.MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_ITERATIONS = intPreferencesKey("pin_iterations")
        val BIOMETRIC = booleanPreferencesKey("lock_biometric")
        val TIMEOUT = stringPreferencesKey("lock_timeout")
        val FAILED = intPreferencesKey("lock_failed_attempts")
        val LOCKED_UNTIL = longPreferencesKey("lock_locked_until")
    }
}
