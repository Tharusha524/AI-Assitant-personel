package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lifepilot.core.database.entity.NoteEntity
import com.lifepilot.core.database.entity.NoteWithCategory
import com.lifepilot.core.database.entity.ProjectEntity
import com.lifepilot.core.database.entity.ProjectMilestoneEntity
import com.lifepilot.core.database.entity.ProjectWithMilestones
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ProjectDao {
    @Transaction
    @Query("SELECT * FROM projects ORDER BY created_at")
    abstract fun observeAll(): Flow<List<ProjectWithMilestones>>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :id")
    abstract fun observe(id: Long): Flow<ProjectWithMilestones?>

    @Query("SELECT * FROM projects WHERE id = :id")
    abstract suspend fun getById(id: Long): ProjectEntity?

    @Insert
    abstract suspend fun insert(project: ProjectEntity): Long

    @Update
    abstract suspend fun update(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Insert
    abstract suspend fun insertMilestones(milestones: List<ProjectMilestoneEntity>)

    @Query("DELETE FROM project_milestones WHERE project_id = :projectId")
    abstract suspend fun deleteMilestones(projectId: Long)

    @Query("UPDATE project_milestones SET is_done = :done WHERE id = :id")
    abstract suspend fun setMilestoneDone(id: Long, done: Boolean)

    @Transaction
    open suspend fun insertWithMilestones(project: ProjectEntity, milestones: List<ProjectMilestoneEntity>): Long {
        val id = insert(project.copy(id = 0))
        insertMilestones(milestones.mapIndexed { i, m -> m.copy(id = 0, projectId = id, position = i) })
        return id
    }

    @Transaction
    open suspend fun updateWithMilestones(project: ProjectEntity, milestones: List<ProjectMilestoneEntity>) {
        update(project)
        deleteMilestones(project.id)
        insertMilestones(milestones.mapIndexed { i, m -> m.copy(id = 0, projectId = project.id, position = i) })
    }
}

@Dao
abstract class NoteDao {
    @Transaction
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updated_at DESC")
    abstract fun observeAll(): Flow<List<NoteWithCategory>>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    abstract fun observe(id: Long): Flow<NoteWithCategory?>

    @Query("SELECT * FROM notes WHERE id = :id")
    abstract suspend fun getById(id: Long): NoteEntity?

    @Insert
    abstract suspend fun insert(note: NoteEntity): Long

    @Update
    abstract suspend fun update(note: NoteEntity)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :id")
    abstract suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("DELETE FROM notes WHERE id = :id")
    abstract suspend fun deleteById(id: Long)
}
