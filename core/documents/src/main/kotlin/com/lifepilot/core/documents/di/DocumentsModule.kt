package com.lifepilot.core.documents.di

import com.lifepilot.core.documents.AndroidDocumentTextReader
import com.lifepilot.domain.knowledge.DocumentTextReader
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DocumentsModule {
    @Binds
    abstract fun bindDocumentTextReader(impl: AndroidDocumentTextReader): DocumentTextReader
}
