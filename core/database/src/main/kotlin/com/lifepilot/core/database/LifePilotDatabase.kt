package com.lifepilot.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.lifepilot.core.database.dao.CategoryDao
import com.lifepilot.core.database.dao.ConversationDao
import com.lifepilot.core.database.dao.MemoryDao
import com.lifepilot.core.database.dao.FocusDao
import com.lifepilot.core.database.dao.GoalDao
import com.lifepilot.core.database.dao.HabitDao
import com.lifepilot.core.database.dao.LifestyleDao
import com.lifepilot.core.database.dao.DocumentDao
import com.lifepilot.core.database.dao.MoneyDao
import com.lifepilot.core.database.dao.NoteDao
import com.lifepilot.core.database.dao.ProjectDao
import com.lifepilot.core.database.dao.TaskDao
import com.lifepilot.core.database.entity.CategoryEntity
import com.lifepilot.core.database.entity.ConversationEntity
import com.lifepilot.core.database.entity.MemoryEntity
import com.lifepilot.core.database.entity.MessageEntity
import com.lifepilot.core.database.entity.FocusSessionEntity
import com.lifepilot.core.database.entity.GoalEntity
import com.lifepilot.core.database.entity.HabitCheckEntity
import com.lifepilot.core.database.entity.HabitEntity
import com.lifepilot.core.database.entity.ExerciseSessionEntity
import com.lifepilot.core.database.entity.MedicationDoseEntity
import com.lifepilot.core.database.entity.DocumentEntity
import com.lifepilot.core.database.entity.DocumentChunkEntity
import com.lifepilot.core.database.entity.MedicationEntity
import com.lifepilot.core.database.entity.MilestoneEntity
import com.lifepilot.core.database.entity.SleepLogEntity
import com.lifepilot.core.database.entity.WaterIntakeEntity
import com.lifepilot.core.database.entity.MoneyCategoryEntity
import com.lifepilot.core.database.entity.MoneyEntryEntity
import com.lifepilot.core.database.entity.SavingsDepositEntity
import com.lifepilot.core.database.entity.SavingsGoalEntity
import com.lifepilot.core.database.entity.NoteEntity
import com.lifepilot.core.database.entity.ProjectEntity
import com.lifepilot.core.database.entity.ProjectMilestoneEntity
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
        ProjectEntity::class,
        ProjectMilestoneEntity::class,
        NoteEntity::class,
        MemoryEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        MoneyCategoryEntity::class,
        MoneyEntryEntity::class,
        SavingsGoalEntity::class,
        SavingsDepositEntity::class,
        WaterIntakeEntity::class,
        ExerciseSessionEntity::class,
        SleepLogEntity::class,
        MedicationEntity::class,
        MedicationDoseEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
    ],
    version = 10,
    exportSchema = true,
)
abstract class LifePilotDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao
    abstract fun goalDao(): GoalDao
    abstract fun habitDao(): HabitDao
    abstract fun focusDao(): FocusDao
    abstract fun projectDao(): ProjectDao
    abstract fun noteDao(): NoteDao
    abstract fun memoryDao(): MemoryDao
    abstract fun conversationDao(): ConversationDao
    abstract fun moneyDao(): MoneyDao
    abstract fun lifestyleDao(): LifestyleDao
    abstract fun documentDao(): DocumentDao

    companion object {
        const val NAME = "lifepilot.db"
    }
}
