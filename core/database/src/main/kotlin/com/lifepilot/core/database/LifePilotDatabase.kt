package com.lifepilot.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.lifepilot.core.database.dao.CategoryDao
import com.lifepilot.core.database.dao.FocusDao
import com.lifepilot.core.database.dao.GoalDao
import com.lifepilot.core.database.dao.HabitDao
import com.lifepilot.core.database.dao.TaskDao
import com.lifepilot.core.database.entity.CategoryEntity
import com.lifepilot.core.database.entity.FocusSessionEntity
import com.lifepilot.core.database.entity.GoalEntity
import com.lifepilot.core.database.entity.HabitCheckEntity
import com.lifepilot.core.database.entity.HabitEntity
import com.lifepilot.core.database.entity.MilestoneEntity
import com.lifepilot.core.database.entity.SubtaskEntity
import com.lifepilot.core.database.entity.TagEntity
import com.lifepilot.core.database.entity.TaskEntity
import com.lifepilot.core.database.entity.TaskTagCrossRef

/**
 * Every version bump needs a migration and a migration test. Destructive migration is never
 * used: user data must survive app updates.
 */
@Database(
    entities = [
        TaskEntity::class,
        CategoryEntity::class,
        SubtaskEntity::class,
        TagEntity::class,
        TaskTagCrossRef::class,
        GoalEntity::class,
        MilestoneEntity::class,
        HabitEntity::class,
        HabitCheckEntity::class,
        FocusSessionEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class LifePilotDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao
    abstract fun goalDao(): GoalDao
    abstract fun habitDao(): HabitDao
    abstract fun focusDao(): FocusDao

    companion object {
        const val NAME = "lifepilot.db"
    }
}
