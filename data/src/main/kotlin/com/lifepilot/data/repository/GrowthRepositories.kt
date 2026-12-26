package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.FocusDao
import com.lifepilot.core.database.dao.GoalDao
import com.lifepilot.core.database.dao.HabitDao
import com.lifepilot.core.database.entity.FocusSessionEntity
import com.lifepilot.core.database.entity.GoalEntity
import com.lifepilot.core.database.entity.GoalWithMilestones
import com.lifepilot.core.database.entity.HabitCheckEntity
import com.lifepilot.core.database.entity.HabitEntity
import com.lifepilot.core.database.entity.HabitWithChecks
import com.lifepilot.core.database.entity.MilestoneEntity
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.Goal
import com.lifepilot.domain.model.GoalDraft
import com.lifepilot.domain.model.GoalStatus
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitDraft
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.InvalidGoalException
import com.lifepilot.domain.model.InvalidHabitException
import com.lifepilot.domain.model.Milestone
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import com.lifepilot.domain.repository.FocusRepository
import com.lifepilot.domain.repository.GoalRepository
import com.lifepilot.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

// ---------------------------------------------------------------- Goals

internal class DefaultGoalRepository @Inject constructor(
    private val dao: GoalDao,
    private val time: TimeSource,
) : GoalRepository {

    override fun observeGoals(): Flow<List<Goal>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeGoal(id: Long): Flow<Goal?> = dao.observe(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun create(draft: GoalDraft): Long {
        val clean = draft.checked()
        val now = now()
        return dao.insertWithMilestones(
            GoalEntity(
                title = clean.title, description = clean.description, targetDate = clean.targetDate?.toEpochDay(),
                colorArgb = clean.colorArgb, status = GoalStatus.ACTIVE.name, createdAt = now, updatedAt = now,
            ),
            clean.milestones.map { MilestoneEntity(title = it.title, targetDate = it.targetDate?.toEpochDay(), isDone = it.isDone) },
        )
    }

    override suspend fun update(id: Long, draft: GoalDraft) {
        val clean = draft.checked()
        val existing = dao.getById(id) ?: throw NoSuchElementException("Goal $id not found")
        dao.updateWithMilestones(
            existing.copy(
                title = clean.title, description = clean.description, targetDate = clean.targetDate?.toEpochDay(),
                colorArgb = clean.colorArgb, updatedAt = now(),
            ),
            clean.milestones.map { MilestoneEntity(title = it.title, targetDate = it.targetDate?.toEpochDay(), isDone = it.isDone) },
        )
    }

    override suspend fun setStatus(id: Long, status: GoalStatus) {
        val existing = dao.getById(id) ?: return
        val now = now()
        dao.update(
            existing.copy(
                status = status.name,
                completedAt = if (status == GoalStatus.COMPLETED) existing.completedAt ?: now else null,
                updatedAt = now,
            ),
        )
    }

    override suspend fun setMilestoneDone(milestoneId: Long, done: Boolean) = dao.setMilestoneDone(milestoneId, done)

    override suspend fun delete(id: Long) = dao.deleteById(id)

    private fun GoalDraft.checked(): GoalDraft {
        val clean = normalized()
        val errors = clean.validate()
        if (errors.isNotEmpty()) throw InvalidGoalException(errors)
        return clean
    }

    private fun now() = time.now().toEpochMilli()
}

internal fun GoalWithMilestones.toDomain() = Goal(
    id = goal.id,
    title = goal.title,
    description = goal.description,
    targetDate = goal.targetDate?.let(LocalDate::ofEpochDay),
    colorArgb = goal.colorArgb,
    status = enumOr(goal.status, GoalStatus.ACTIVE),
    createdAt = Instant.ofEpochMilli(goal.createdAt),
    completedAt = goal.completedAt?.let(Instant::ofEpochMilli),
    milestones = milestones.sortedBy { it.position }.map {
        Milestone(it.id, it.title, it.targetDate?.let(LocalDate::ofEpochDay), it.isDone)
    },
)

// ---------------------------------------------------------------- Habits

internal class DefaultHabitRepository @Inject constructor(
    private val dao: HabitDao,
    private val time: TimeSource,
) : HabitRepository {

    override fun observeHabits(): Flow<List<Habit>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeHabit(id: Long): Flow<Habit?> = dao.observe(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun create(draft: HabitDraft): Long {
        val clean = draft.checked()
        return dao.insert(clean.toEntity(HabitEntity(title = "", frequency = "", createdAt = time.now().toEpochMilli())))
    }

    override suspend fun update(id: Long, draft: HabitDraft) {
        val clean = draft.checked()
        val existing = dao.getById(id) ?: throw NoSuchElementException("Habit $id not found")
        dao.update(clean.toEntity(existing))
    }

    override suspend fun setArchived(id: Long, archived: Boolean) = dao.setArchived(id, archived)

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun setDone(id: Long, date: LocalDate, done: Boolean) {
        if (done) dao.insertCheck(HabitCheckEntity(id, date.toEpochDay())) else dao.deleteCheck(id, date.toEpochDay())
    }

    override suspend fun markReminderShown(id: Long, at: Instant) = dao.setLastReminderAt(id, at.toEpochMilli())

    private fun HabitDraft.checked(): HabitDraft {
        val clean = normalized()
        val errors = clean.validate()
        if (errors.isNotEmpty()) throw InvalidHabitException(errors)
        return clean
    }

    private fun HabitDraft.toEntity(base: HabitEntity) = base.copy(
        title = title,
        frequency = schedule.frequency.name,
        days = schedule.days.toBits(),
        timesPerWeek = schedule.timesPerWeek,
        reminderMinute = reminderTime?.toMinuteOfDay(),
        colorArgb = colorArgb,
    )
}

internal fun HabitWithChecks.toDomain() = Habit(
    id = habit.id,
    title = habit.title,
    schedule = HabitSchedule(
        frequency = enumOr(habit.frequency, HabitFrequency.DAILY),
        days = habit.days.toDays(),
        timesPerWeek = habit.timesPerWeek,
    ),
    reminderTime = habit.reminderMinute?.takeIf { it in 0 until 24 * 60 }?.let(::minuteOfDayToLocalTime),
    colorArgb = habit.colorArgb,
    createdAt = Instant.ofEpochMilli(habit.createdAt),
    archived = habit.archived,
    checks = checks.map { LocalDate.ofEpochDay(it.date) }.toSet(),
    lastReminderAt = habit.lastReminderAt?.let(Instant::ofEpochMilli),
)

private fun Set<DayOfWeek>.toBits(): Int = fold(0) { bits, day -> bits or (1 shl (day.value - 1)) }

private fun Int.toDays(): Set<DayOfWeek> = DayOfWeek.entries.filter { this and (1 shl (it.value - 1)) != 0 }.toSet()

// ---------------------------------------------------------------- Focus

internal class DefaultFocusRepository @Inject constructor(
    private val dao: FocusDao,
    private val time: TimeSource,
) : FocusRepository {

    override fun observeSessions(): Flow<List<FocusSession>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeRunning(): Flow<FocusSession?> = dao.observeRunning().map { it?.toDomain() }

    override suspend fun start(kind: FocusKind, minutes: Int, taskId: Long?): FocusSession {
        require(minutes in 1..MAX_MINUTES) { "minutes out of range: $minutes" }
        val now = time.now()
        val closed = dao.getRunning().map { it.closedAt(now, completed = null) }
        val next = FocusSessionEntity(kind = kind.name, taskId = taskId, startedAt = now.toEpochMilli(), plannedMinutes = minutes)
        val id = dao.replaceRunning(closed, next)
        return next.copy(id = id).toDomain()
    }

    override suspend fun finishRunning(completed: Boolean): FocusSession? {
        val now = time.now()
        val running = dao.getRunning()
        if (running.isEmpty()) return null
        val closed = running.map { it.closedAt(now, completed) }
        closed.forEach { dao.update(it) }
        return closed.first().toDomain()
    }

    /**
     * Ends at [now], or at the planned end if that has already passed. [completed] null means
     * "work it out": completed only if the planned end was reached.
     */
    private fun FocusSessionEntity.closedAt(now: Instant, completed: Boolean?): FocusSessionEntity {
        val plannedEnd = startedAt + plannedMinutes * 60_000L
        val end = minOf(now.toEpochMilli(), plannedEnd)
        return copy(endedAt = end, completed = completed ?: (now.toEpochMilli() >= plannedEnd))
    }

    companion object {
        const val MAX_MINUTES = 240
    }
}

internal fun FocusSessionEntity.toDomain() = FocusSession(
    id = id,
    kind = enumOr(kind, FocusKind.FOCUS),
    taskId = taskId,
    startedAt = Instant.ofEpochMilli(startedAt),
    plannedMinutes = plannedMinutes,
    endedAt = endedAt?.let(Instant::ofEpochMilli),
    completed = completed,
)
