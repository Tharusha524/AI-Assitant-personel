package com.lifepilot.core.llm.di

import com.lifepilot.core.llm.LlamaEngine
import com.lifepilot.domain.ai.LanguageModel
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LlmModule {
    @Binds
    abstract fun bindLanguageModel(engine: LlamaEngine): LanguageModel
}
