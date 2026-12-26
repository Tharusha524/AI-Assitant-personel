package com.lifepilot.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.lifepilot.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesDataSource @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val preferences: Flow<UserPreferences> = dataStore.data
        // A read error must not crash the app: fall back to defaults.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toUserPreferences() }
        .distinctUntilChanged()

    suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        dataStore.edit { stored ->
            stored.writeUserPreferences(transform(stored.toUserPreferences()))
        }
    }

    /**
     * The stored settings by key name. Values are Boolean, Int, String or Set<String>. Only the
     * app's own keys are included.
     */
    suspend fun snapshot(): Map<String, Any> {
        val stored = dataStore.data.first()
        return PreferenceKeys.ALL.mapNotNull { key -> stored[key]?.let { key.name to it } }.toMap()
    }

    /**
     * Replaces all settings with [values] (same shape as [snapshot]). Unknown keys and values of
     * the wrong type are skipped, so a damaged backup cannot store junk.
     */
    suspend fun replaceAll(values: Map<String, Any>) {
        dataStore.edit { stored ->
            stored.clear()
            val k = PreferenceKeys
            for (key in k.BOOLEANS) (values[key.name] as? Boolean)?.let { stored[key] = it }
            for (key in k.INTS) (values[key.name] as? Int)?.let { stored[key] = it }
            for (key in k.STRINGS) (values[key.name] as? String)?.let { stored[key] = it }
            for (key in k.STRING_SETS) {
                (values[key.name] as? Set<*>)?.takeIf { set -> set.all { it is String } }?.let { set ->
                    stored[key] = set.filterIsInstance<String>().toSet()
                }
            }
        }
    }

    /** Back to the first-run defaults. */
    suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
