package com.lifepilot.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.lifepilot.core.database.dao.CategoryDao
import com.lifepilot.core.database.dao.TaskDao
import com.lifepilot.core.database.entity.CategoryEntity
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
    ],
    version = 3,
    exportSchema = true,
)
abstract class LifePilotDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        const val NAME = "lifepilot.db"
    }
}
