package com.lifepilot.core.llm.di

import com.lifepilot.core.llm.LlamaEngine
import com.lifepilot.core.llm.whisper.WhisperTranscriber
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.voice.Transcriber
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LlmModule {
    @Binds
    abstract fun bindLanguageModel(engine: LlamaEngine): LanguageModel

    @Binds
    abstract fun bindTranscriber(whisper: WhisperTranscriber): Transcriber
}
