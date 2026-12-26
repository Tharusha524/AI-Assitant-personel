package com.lifepilot.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Dates are epoch days; moments are epoch ms (UTC); enums by name. */
@Entity(tableName = "projects", indices = [Index("status")])
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    @ColumnInfo(name = "start_date") val startDate: Long? = null,
    val deadline: Long? = null,
    val status: String,
    @ColumnInfo(name = "color_argb") val colorArgb: Int? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
)

@Entity(
    tableName = "project_milestones",
    foreignKeys = [ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["project_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("project_id")],
)
data class ProjectMilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "project_id") val projectId: Long = 0,
    val title: String,
    @ColumnInfo(name = "target_date") val targetDate: Long? = null,
    @ColumnInfo(name = "is_done") val isDone: Boolean = false,
    val position: Int = 0,
)

data class ProjectWithMilestones(
    @Embedded val project: ProjectEntity,
    @Relation(parentColumn = "id", entityColumn = "project_id") val milestones: List<ProjectMilestoneEntity>,
)

/** Deleting a category, task or project keeps the note; only the link is cleared. */
@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["category_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["task_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = ProjectEntity::class, parentColumns = ["id"], childColumns = ["project_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("category_id"), Index("task_id"), Index("project_id"), Index("updated_at")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val body: String = "",
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    @ColumnInfo(name = "task_id") val taskId: Long? = null,
    @ColumnInfo(name = "project_id") val projectId: Long? = null,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

data class NoteWithCategory(
    @Embedded val note: NoteEntity,
    @Relation(parentColumn = "category_id", entityColumn = "id") val category: CategoryEntity?,
)
