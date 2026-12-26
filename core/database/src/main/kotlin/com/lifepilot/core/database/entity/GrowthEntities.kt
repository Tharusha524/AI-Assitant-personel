package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Dates are epoch days; moments are epoch ms (UTC); enums by name. */
@Entity(tableName = "goals", indices = [Index("status")])
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    @ColumnInfo(name = "target_date") val targetDate: Long? = null,
    @ColumnInfo(name = "color_argb") val colorArgb: Int? = null,
    val status: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
)

@Entity(
    tableName = "milestones",
    foreignKeys = [ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goal_id")],
)
data class MilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "goal_id") val goalId: Long = 0,
    val title: String,
    @ColumnInfo(name = "target_date") val targetDate: Long? = null,
    @ColumnInfo(name = "is_done") val isDone: Boolean = false,
    val position: Int = 0,
)

data class GoalWithMilestones(
    @Embedded val goal: GoalEntity,
    @Relation(parentColumn = "id", entityColumn = "goal_id") val milestones: List<MilestoneEntity>,
)

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val frequency: String,
    /** Bit 0 = Monday ... bit 6 = Sunday. */
    @ColumnInfo(defaultValue = "0") val days: Int = 0,
    @ColumnInfo(name = "times_per_week", defaultValue = "1") val timesPerWeek: Int = 1,
    @ColumnInfo(name = "reminder_minute") val reminderMinute: Int? = null,
    @ColumnInfo(name = "color_argb") val colorArgb: Int? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(name = "last_reminder_at") val lastReminderAt: Long? = null,
)

/** One row per day the habit was done. */
@Entity(
    tableName = "habit_checks",
    primaryKeys = ["habit_id", "date"],
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habit_id"], onDelete = ForeignKey.CASCADE)],
)
data class HabitCheckEntity(
    @ColumnInfo(name = "habit_id") val habitId: Long,
    val date: Long,
)

data class HabitWithChecks(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habit_id") val checks: List<HabitCheckEntity>,
)

@Entity(
    tableName = "focus_sessions",
    foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["task_id"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("task_id"), Index("started_at")],
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    @ColumnInfo(name = "task_id") val taskId: Long? = null,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "planned_minutes") val plannedMinutes: Int,
    @ColumnInfo(name = "ended_at") val endedAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val completed: Boolean = false,
)
