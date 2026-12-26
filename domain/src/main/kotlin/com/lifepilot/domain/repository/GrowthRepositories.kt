package com.lifepilot.domain.repository

import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalDraft
import com.lifepilot.domain.model.GoalStatus
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitDraft
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** Drafts are validated here as a last guard, like tasks. */
interface GoalRepository {
    fun observeGoals(): Flow<List<Goal>>
    fun observeGoal(id: Long): Flow<Goal?>
    suspend fun create(draft: GoalDraft): Long
    suspend fun update(id: Long, draft: GoalDraft)
    suspend fun setStatus(id: Long, status: GoalStatus)
    suspend fun setMilestoneDone(milestoneId: Long, done: Boolean)

    /** Linked tasks are kept; they just lose the link. */
    suspend fun delete(id: Long)
}

interface HabitRepository {
    fun observeHabits(): Flow<List<Habit>>
    fun observeHabit(id: Long): Flow<Habit?>
    suspend fun create(draft: HabitDraft): Long
    suspend fun update(id: Long, draft: HabitDraft)
    suspend fun setArchived(id: Long, archived: Boolean)
    suspend fun delete(id: Long)

    /** Marks [date] done or not done. Doing it twice is harmless. */
    suspend fun setDone(id: Long, date: LocalDate, done: Boolean)
    suspend fun markReminderShown(id: Long, at: Instant)
}

interface FocusRepository {
    fun observeSessions(): Flow<List<FocusSession>>

    /** The session without an end time, if any. At most one runs at a time. */
    fun observeRunning(): Flow<FocusSession?>

    /**
     * Ends any running session first, then starts a new one. The old session counts as
     * completed only if its planned end had already passed.
     */
    suspend fun start(kind: FocusKind, minutes: Int, taskId: Long?): FocusSession

    /** Ends the running session. [completed] is true when it reached its planned end. */
    suspend fun finishRunning(completed: Boolean): FocusSession?
}

/**
 * Runs the focus timer: saves the session and keeps its notification and end alarm in step.
 * Screens call this rather than [FocusRepository.start] so the alarm is never forgotten.
 */
interface FocusTimer {
    suspend fun start(kind: FocusKind, minutes: Int, taskId: Long?)

    /** Stops the running session early. Does nothing when none is running. */
    suspend fun stop()

    /**
     * Ends a session whose time is up (if its alarm has not come yet) and puts back a lost
     * notification or alarm. Safe to call any time.
     */
    suspend fun refresh()
}
