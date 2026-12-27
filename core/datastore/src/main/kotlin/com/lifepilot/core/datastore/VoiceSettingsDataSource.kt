package com.lifepilot.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import com.lifepilot.domain.voice.VoiceSettings
import com.lifepilot.domain.voice.VoiceSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

/** The DataStore for voice settings ("voice_settings"). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class VoiceStore

@Singleton
class VoiceSettingsDataSource @Inject constructor(
    @param:VoiceStore private val dataStore: DataStore<Preferences>,
) : VoiceSettingsRepository {

    override val settings: Flow<VoiceSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { VoiceSettings(speakReplies = it[SPEAK] ?: false, speechRate = (it[RATE] ?: 1f).coerceIn(MIN_RATE, MAX_RATE)) }
        .distinctUntilChanged()

    override suspend fun setSpeakReplies(enabled: Boolean) {
        dataStore.edit { it[SPEAK] = enabled }
    }

    override suspend fun setSpeechRate(rate: Float) {
        dataStore.edit { it[RATE] = rate.coerceIn(MIN_RATE, MAX_RATE) }
    }

    private companion object {
        val SPEAK = booleanPreferencesKey("speak_replies")
        val RATE = floatPreferencesKey("speech_rate")
        const val MIN_RATE = 0.5f
        const val MAX_RATE = 2f
    }
}
