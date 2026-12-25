package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Times are stored as epoch milliseconds (UTC). Enums are stored by name so their order can
 * change without breaking stored data. Mapping to domain models happens in the data layer.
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
    ],
    indices = [Index("category_id"), Index("status"), Index("due_at")],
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
    @ColumnInfo(name = "due_at") val dueAt: Long? = null,
    /** False when only a due date was set, without a time of day. */
    @ColumnInfo(name = "due_has_time") val dueHasTime: Boolean = false,
    @ColumnInfo(name = "estimated_minutes") val estimatedMinutes: Int? = null,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
)
