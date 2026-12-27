package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dates are epoch days; times of day are minutes after midnight; moments are epoch ms (UTC). */
@Entity(tableName = "water_intake", indices = [Index("date")])
data class WaterIntakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    @ColumnInfo(name = "amount_ml") val amountMl: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "exercise_sessions", indices = [Index("date")])
data class ExerciseSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val kind: String,
    val minutes: Int,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** One night per date (the morning woken up). */
@Entity(tableName = "sleep_logs", indices = [Index(value = ["date"], unique = true)])
data class SleepLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    @ColumnInfo(name = "bedtime_minute") val bedtimeMinute: Int,
    @ColumnInfo(name = "wake_minute") val wakeMinute: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** [times] are minutes after midnight, comma separated and sorted ("480,1200"). */
@Entity(tableName = "medications")
data class MedicationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dose: String = "",
    val times: String,
    val active: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "last_reminder_at") val lastReminderAt: Long? = null,
)

/** A dose marked as taken. Deleting the medicine deletes these. */
@Entity(
    tableName = "medication_doses",
    foreignKeys = [ForeignKey(entity = MedicationEntity::class, parentColumns = ["id"], childColumns = ["medication_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["medication_id", "date", "minute"], unique = true), Index("date")],
)
data class MedicationDoseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "medication_id") val medicationId: Long,
    val date: Long,
    val minute: Int,
    @ColumnInfo(name = "taken_at") val takenAt: Long,
)
