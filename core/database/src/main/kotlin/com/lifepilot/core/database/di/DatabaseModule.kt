package com.lifepilot.core.database.di

import android.content.Context
import androidx.room.Room
import com.lifepilot.core.database.ALL_MIGRATIONS
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.core.database.dao.CategoryDao
import com.lifepilot.core.database.dao.FocusDao
import com.lifepilot.core.database.dao.GoalDao
import com.lifepilot.core.database.dao.HabitDao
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
}
