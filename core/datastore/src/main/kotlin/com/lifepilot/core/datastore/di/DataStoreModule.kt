package com.lifepilot.core.datastore.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.lifepilot.core.datastore.AiSettingsDataSource
import com.lifepilot.core.datastore.AiStore
import com.lifepilot.core.datastore.RoboFaceSettingsDataSource
import com.lifepilot.core.datastore.SecurityStore
import com.lifepilot.core.datastore.VoiceSettingsDataSource
import com.lifepilot.core.datastore.VoiceStore
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import com.lifepilot.domain.voice.VoiceSettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile("user_preferences") },
        )

    @Provides
    @Singleton
    @SecurityStore
    fun provideSecurityDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile("app_lock") },
        )

    @Provides
    @Singleton
    @AiStore
    fun provideAiDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile("ai_settings") },
        )

    @Provides
    fun provideAiSettingsRepository(source: AiSettingsDataSource): AiSettingsRepository = source

    @Provides
    @Singleton
    @VoiceStore
    fun provideVoiceDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile("voice_settings") },
        )

    @Provides
    fun provideVoiceSettingsRepository(source: VoiceSettingsDataSource): VoiceSettingsRepository = source

    @Provides
    fun provideRoboFaceSettingsRepository(source: RoboFaceSettingsDataSource): RoboFaceSettingsRepository = source
}
