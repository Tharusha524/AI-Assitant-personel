package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lifepilot.core.database.entity.FocusSessionEntity
import com.lifepilot.core.database.entity.GoalEntity
import com.lifepilot.core.database.entity.GoalWithMilestones
import com.lifepilot.core.database.entity.HabitCheckEntity
import com.lifepilot.core.database.entity.HabitEntity
import com.lifepilot.core.database.entity.HabitWithChecks
import com.lifepilot.core.database.entity.MilestoneEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class GoalDao {
    @Transaction
    @Query("SELECT * FROM goals ORDER BY created_at")
    abstract fun observeAll(): Flow<List<GoalWithMilestones>>

    @Transaction
    @Query("SELECT * FROM goals WHERE id = :id")
    abstract fun observe(id: Long): Flow<GoalWithMilestones?>

    @Query("SELECT * FROM goals WHERE id = :id")
    abstract suspend fun getById(id: Long): GoalEntity?

    @Insert
    abstract suspend fun insert(goal: GoalEntity): Long

    @Update
    abstract suspend fun update(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Insert
    abstract suspend fun insertMilestones(milestones: List<MilestoneEntity>)

    @Query("DELETE FROM milestones WHERE goal_id = :goalId")
    abstract suspend fun deleteMilestones(goalId: Long)

    @Query("UPDATE milestones SET is_done = :done WHERE id = :id")
    abstract suspend fun setMilestoneDone(id: Long, done: Boolean)

    @Transaction
    open suspend fun insertWithMilestones(goal: GoalEntity, milestones: List<MilestoneEntity>): Long {
        val id = insert(goal.copy(id = 0))
        insertMilestones(milestones.mapIndexed { i, m -> m.copy(id = 0, goalId = id, position = i) })
        return id
    }

    @Transaction
    open suspend fun updateWithMilestones(goal: GoalEntity, milestones: List<MilestoneEntity>) {
        update(goal)
        deleteMilestones(goal.id)
        insertMilestones(milestones.mapIndexed { i, m -> m.copy(id = 0, goalId = goal.id, position = i) })
    }
}

@Dao
abstract class HabitDao {
    @Transaction
    @Query("SELECT * FROM habits ORDER BY created_at")
    abstract fun observeAll(): Flow<List<HabitWithChecks>>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :id")
    abstract fun observe(id: Long): Flow<HabitWithChecks?>

    @Query("SELECT * FROM habits WHERE id = :id")
    abstract suspend fun getById(id: Long): HabitEntity?

    @Insert
    abstract suspend fun insert(habit: HabitEntity): Long

    @Update
    abstract suspend fun update(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("UPDATE habits SET archived = :archived WHERE id = :id")
    abstract suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE habits SET last_reminder_at = :at WHERE id = :id")
    abstract suspend fun setLastReminderAt(id: Long, at: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertCheck(check: HabitCheckEntity)

    @Query("DELETE FROM habit_checks WHERE habit_id = :habitId AND date = :date")
    abstract suspend fun deleteCheck(habitId: Long, date: Long)
}

@Dao
abstract class FocusDao {
    @Query("SELECT * FROM focus_sessions ORDER BY started_at DESC")
    abstract fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE ended_at IS NULL ORDER BY started_at DESC LIMIT 1")
    abstract fun observeRunning(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_sessions WHERE ended_at IS NULL ORDER BY started_at DESC")
    abstract suspend fun getRunning(): List<FocusSessionEntity>

    @Insert
    abstract suspend fun insert(session: FocusSessionEntity): Long

    @Update
    abstract suspend fun update(session: FocusSessionEntity)

    /** Closes whatever is running and starts [next], in one step. */
    @Transaction
    open suspend fun replaceRunning(closed: List<FocusSessionEntity>, next: FocusSessionEntity): Long {
        closed.forEach { update(it) }
        return insert(next)
    }
}
