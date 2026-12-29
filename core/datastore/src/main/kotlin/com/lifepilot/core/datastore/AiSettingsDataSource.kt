package com.lifepilot.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.lifepilot.domain.ai.AiSettings
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.ai.ReplyLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * The DataStore for AI settings. Kept apart from the main preferences because the active
 * model is a file on this phone only: a backup restored elsewhere must not point at it.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AiStore

@Singleton
class AiSettingsDataSource @Inject constructor(
    @param:AiStore private val dataStore: DataStore<Preferences>,
) : AiSettingsRepository {

    override val settings: Flow<AiSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toSettings() }
        .distinctUntilChanged()

    override suspend fun setActiveModel(fileName: String?) {
        dataStore.edit { if (fileName == null) it.remove(MODEL) else it[MODEL] = fileName }
    }

    override suspend fun setContextSize(tokens: Int) {
        dataStore.edit { it[CONTEXT] = tokens.coerceIn(512, 8192) }
    }

    override suspend fun setThreads(threads: Int) {
        dataStore.edit { it[THREADS] = threads.coerceIn(0, 8) }
    }

    override suspend fun setUnloadAfterMinutes(minutes: Int) {
        dataStore.edit { it[UNLOAD] = minutes.coerceIn(1, 60) }
    }

    override suspend fun setBatterySaver(enabled: Boolean) {
        dataStore.edit { it[BATTERY] = enabled }
    }

    override suspend fun setReplyLanguage(language: ReplyLanguage) {
        dataStore.edit { it[LANGUAGE] = language.name }
    }

    override suspend fun setOnlineLookup(enabled: Boolean) {
        dataStore.edit { it[ONLINE] = enabled }
    }

    private fun Preferences.toSettings() = AiSettings(
        activeModelFile = this[MODEL],
        contextSize = (this[CONTEXT] ?: AiSettings.DEFAULT_CONTEXT).coerceIn(512, 8192),
        threads = (this[THREADS] ?: 0).coerceIn(0, 8),
        unloadAfterMinutes = (this[UNLOAD] ?: AiSettings.DEFAULT_UNLOAD_MINUTES).coerceIn(1, 60),
        batterySaver = this[BATTERY] ?: false,
        replyLanguage = ReplyLanguage.entries.firstOrNull { it.name == this[LANGUAGE] } ?: ReplyLanguage.SAME_AS_USER,
        onlineLookup = this[ONLINE] ?: false,
    )

    private companion object {
        val MODEL = stringPreferencesKey("active_model")
        val CONTEXT = intPreferencesKey("context_size")
        val THREADS = intPreferencesKey("threads")
        val UNLOAD = intPreferencesKey("unload_minutes")
        val BATTERY = booleanPreferencesKey("battery_saver")
        val ONLINE = booleanPreferencesKey("online_lookup")
        val LANGUAGE = stringPreferencesKey("reply_language")
    }
}
