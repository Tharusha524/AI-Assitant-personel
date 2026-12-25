package com.lifepilot.data.di

import com.lifepilot.core.common.SystemTimeSource
import com.lifepilot.core.common.TimeSource
import com.lifepilot.data.repository.DefaultTaskRepository
import com.lifepilot.data.repository.DefaultUserPreferencesRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {
    @Binds
    abstract fun bindUserPreferencesRepository(
        impl: DefaultUserPreferencesRepository,
    ): UserPreferencesRepository

    @Binds
    abstract fun bindTaskRepository(impl: DefaultTaskRepository): TaskRepository
}

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideTimeSource(): TimeSource = SystemTimeSource()
}
