package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Instants are epoch milliseconds (UTC). The due date is an epoch day plus an optional
 * minute of the day, so "due Friday" stays Friday when the phone changes time zone.
 * Enums are stored by name. Mapping to domain models happens in the data layer.
 */
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            // Deleting a category must never delete the user's tasks.
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = GoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            // Deleting a goal keeps its tasks.
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            // Deleting a project keeps its tasks.
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("category_id"), Index("status"), Index("due_date"), Index("goal_id"), Index("project_id")],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    val priority: String,
    val status: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "due_date") val dueDate: Long? = null,
    @ColumnInfo(name = "due_minute") val dueMinute: Int? = null,
    @ColumnInfo(name = "estimated_minutes") val estimatedMinutes: Int? = null,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
    @ColumnInfo(name = "reminder_minutes") val reminderMinutes: Int? = null,
    @ColumnInfo(name = "recurrence_frequency") val recurrenceFrequency: String? = null,
    @ColumnInfo(name = "recurrence_interval", defaultValue = "1") val recurrenceInterval: Int = 1,
    /** Bit 0 = Monday ... bit 6 = Sunday. */
    @ColumnInfo(name = "recurrence_days", defaultValue = "0") val recurrenceDays: Int = 0,
    @ColumnInfo(name = "recurrence_month_day") val recurrenceMonthDay: Int? = null,
    @ColumnInfo(name = "postponed_count", defaultValue = "0") val postponedCount: Int = 0,
    /** Epoch ms the snoozed reminder fires at, instead of its normal time. */
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: Long? = null,
    /** Epoch ms of the reminder that was last shown, so it is never shown twice. */
    @ColumnInfo(name = "last_reminder_at") val lastReminderAt: Long? = null,
    @ColumnInfo(name = "goal_id") val goalId: Long? = null,
    @ColumnInfo(name = "project_id") val projectId: Long? = null,
)
