package com.lifepilot.core.database.di

import android.content.Context
import androidx.room.Room
import com.lifepilot.core.database.ALL_MIGRATIONS
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.core.database.dao.CategoryDao
import com.lifepilot.core.database.dao.FocusDao
import com.lifepilot.core.database.dao.GoalDao
import com.lifepilot.core.database.dao.HabitDao
import com.lifepilot.core.database.dao.NoteDao
import com.lifepilot.core.database.dao.ConversationDao
import com.lifepilot.core.database.dao.MemoryDao
import com.lifepilot.core.database.dao.LifestyleDao
import com.lifepilot.core.database.dao.DocumentDao
import com.lifepilot.core.database.dao.MoneyDao
import com.lifepilot.core.database.dao.ProjectDao
import com.lifepilot.core.database.dao.TaskDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LifePilotDatabase =
        Room.databaseBuilder(context, LifePilotDatabase::class.java, LifePilotDatabase.NAME)
            .addMigrations(*ALL_MIGRATIONS)
            .build()

    @Provides
    fun provideTaskDao(database: LifePilotDatabase): TaskDao = database.taskDao()

    @Provides
    fun provideCategoryDao(database: LifePilotDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideGoalDao(database: LifePilotDatabase): GoalDao = database.goalDao()

    @Provides
    fun provideHabitDao(database: LifePilotDatabase): HabitDao = database.habitDao()

    @Provides
    fun provideFocusDao(database: LifePilotDatabase): FocusDao = database.focusDao()

    @Provides
    fun provideProjectDao(database: LifePilotDatabase): ProjectDao = database.projectDao()

    @Provides
    fun provideNoteDao(database: LifePilotDatabase): NoteDao = database.noteDao()

    @Provides
    fun provideMemoryDao(database: LifePilotDatabase): MemoryDao = database.memoryDao()

    @Provides
    fun provideConversationDao(database: LifePilotDatabase): ConversationDao = database.conversationDao()

    @Provides
    fun provideMoneyDao(database: LifePilotDatabase): MoneyDao = database.moneyDao()

    @Provides
    fun provideLifestyleDao(database: LifePilotDatabase): LifestyleDao = database.lifestyleDao()

    @Provides
    fun provideDocumentDao(database: LifePilotDatabase): DocumentDao = database.documentDao()
}
