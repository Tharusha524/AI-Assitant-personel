package com.lifepilot.data.di

import com.lifepilot.core.common.SystemTimeSource
import com.lifepilot.core.common.TimeSource
import com.lifepilot.data.backup.DefaultBackupRepository
import com.lifepilot.data.repository.DefaultFocusRepository
import com.lifepilot.data.repository.DefaultGoalRepository
import com.lifepilot.data.repository.DefaultHabitRepository
import com.lifepilot.data.repository.DefaultNoteRepository
import com.lifepilot.data.repository.DefaultProjectRepository
import com.lifepilot.data.repository.DefaultTaskRepository
import com.lifepilot.data.repository.DefaultUserPreferencesRepository
import com.lifepilot.data.security.DefaultAppLockRepository
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.domain.repository.BackupRepository
import com.lifepilot.domain.repository.FocusRepository
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.ProjectRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.data.repository.DefaultConversationRepository
import com.lifepilot.data.repository.DefaultMemoryRepository
import com.lifepilot.domain.ai.ConversationRepository
import com.lifepilot.domain.ai.MemoryRepository
import com.lifepilot.data.repository.DefaultLifestyleRepository
import com.lifepilot.data.repository.DefaultMoneyRepository
import com.lifepilot.domain.lifestyle.LifestyleRepository
import com.lifepilot.domain.analytics.AnalyticsReporter
import com.lifepilot.domain.analytics.ReportReader
import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.data.repository.DefaultDocumentRepository
import com.lifepilot.domain.finance.MoneyRepository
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

    @Binds
    abstract fun bindReportReader(impl: AnalyticsReporter): ReportReader

    @Binds
    abstract fun bindDocumentRepository(impl: DefaultDocumentRepository): DocumentRepository

    @Binds
    abstract fun bindGoalRepository(impl: DefaultGoalRepository): GoalRepository

    @Binds
    abstract fun bindHabitRepository(impl: DefaultHabitRepository): HabitRepository

    @Binds
    abstract fun bindFocusRepository(impl: DefaultFocusRepository): FocusRepository

    @Binds
    abstract fun bindProjectRepository(impl: DefaultProjectRepository): ProjectRepository

    @Binds
    abstract fun bindNoteRepository(impl: DefaultNoteRepository): NoteRepository

    @Binds
    abstract fun bindBackupRepository(impl: DefaultBackupRepository): BackupRepository

    @Binds
    abstract fun bindAppLockRepository(impl: DefaultAppLockRepository): AppLockRepository

    @Binds
    abstract fun bindMemoryRepository(impl: DefaultMemoryRepository): MemoryRepository

    @Binds
    abstract fun bindConversationRepository(impl: DefaultConversationRepository): ConversationRepository

    @Binds
    abstract fun bindMoneyRepository(impl: DefaultMoneyRepository): MoneyRepository

    @Binds
    abstract fun bindLifestyleRepository(impl: DefaultLifestyleRepository): LifestyleRepository
}

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideTimeSource(): TimeSource = SystemTimeSource()
}
