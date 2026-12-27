package com.lifepilot.core.voice.di

import com.lifepilot.core.voice.AndroidSpeaker
import com.lifepilot.core.voice.AndroidVoiceInput
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.VoiceInput
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class VoiceModule {
    @Binds
    abstract fun bindSpeaker(impl: AndroidSpeaker): Speaker

    @Binds
    abstract fun bindVoiceInput(impl: AndroidVoiceInput): VoiceInput
}
