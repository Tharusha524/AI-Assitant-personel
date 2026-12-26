package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.GoalDraft
import com.lifepilot.domain.model.GoalDraftError
import com.lifepilot.domain.model.GoalProgress
import com.lifepilot.domain.model.GoalStatus
import com.lifepilot.domain.model.HabitDraft
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.InvalidGoalException
import com.lifepilot.domain.model.InvalidHabitException
import com.lifepilot.domain.model.MilestoneDraft
import com.lifepilot.domain.model.TaskDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private class TestClock(var instant: Instant, private val zoneId: ZoneId) : TimeSource {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zoneId
    fun advance(minutes: Long) { instant = instant.plus(Duration.ofMinutes(minutes)) }
}

@RunWith(AndroidJUnit4::class)
class GrowthRepositoriesTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 25)
    private val clock = TestClock(today.atTime(10, 0).atZone(zone).toInstant(), zone)

    private lateinit var db: LifePilotDatabase
    private lateinit var goals: DefaultGoalRepository
    private lateinit var habits: DefaultHabitRepository
    private lateinit var focus: DefaultFocusRepository
    private lateinit var tasks: DefaultTaskRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java)
            .build()
        goals = DefaultGoalRepository(db.goalDao(), clock)
        habits = DefaultHabitRepository(db.habitDao(), clock)
        focus = DefaultFocusRepository(db.focusDao(), clock)
        tasks = DefaultTaskRepository(db.taskDao(), db.categoryDao(), clock)
    }

    @After
    fun tearDown() = db.close()

    // ------------------------------------------------------------ goals

    @Test
    fun goalIsSavedWithMilestonesInOrder() = runTest {
        val id = goals.create(
            GoalDraft(
                title = "  Finish thesis ",
                description = "Final year",
                targetDate = today.plusMonths(3),
                milestones = listOf(MilestoneDraft("Outline"), MilestoneDraft("Draft", today.plusMonths(1)), MilestoneDraft("  ")),
            ),
        )
        val goal = goals.observeGoal(id).first()!!
        assertEquals("Finish thesis", goal.title)
        assertEquals(today.plusMonths(3), goal.targetDate)
        assertEquals(GoalStatus.ACTIVE, goal.status)
        // The blank milestone is dropped by normalization.
        assertEquals(listOf("Outline", "Draft"), goal.milestones.map { it.title })
        assertEquals(today.plusMonths(1), goal.milestones[1].targetDate)
    }

    @Test
    fun updateReplacesMilestonesAndKeepsDoneState() = runTest {
        val id = goals.create(GoalDraft("Run 10k", milestones = listOf(MilestoneDraft("5k"), MilestoneDraft("8k"))))
        val first = goals.observeGoal(id).first()!!.milestones.first()
        goals.setMilestoneDone(first.id, true)

        val edited = goals.observeGoal(id).first()!!.toDraft().let {
            it.copy(milestones = listOf(MilestoneDraft("Warm-up")) + it.milestones)
        }
        goals.update(id, edited)

        val goal = goals.observeGoal(id).first()!!
        assertEquals(listOf("Warm-up", "5k", "8k"), goal.milestones.map { it.title })
        assertEquals(listOf(false, true, false), goal.milestones.map { it.isDone })
    }

    @Test
    fun invalidGoalIsRejected() = runTest {
        try {
            goals.create(GoalDraft("   "))
            fail("expected InvalidGoalException")
        } catch (e: InvalidGoalException) {
            assertEquals(listOf(GoalDraftError.TITLE_BLANK), e.errors)
        }
        assertTrue(goals.observeGoals().first().isEmpty())
    }

    @Test
    fun completingAndReopeningAGoalSetsCompletedAt() = runTest {
        val id = goals.create(GoalDraft("Learn Kotlin"))
        goals.setStatus(id, GoalStatus.COMPLETED)
        val done = goals.observeGoal(id).first()!!
        assertEquals(GoalStatus.COMPLETED, done.status)
        assertEquals(clock.now(), done.completedAt)

        goals.setStatus(id, GoalStatus.ACTIVE)
        assertNull(goals.observeGoal(id).first()!!.completedAt)
    }

    @Test
    fun linkedTasksCountTowardsProgressAndSurviveGoalDeletion() = runTest {
        val goalId = goals.create(GoalDraft("Portfolio", milestones = listOf(MilestoneDraft("Pick projects"))))
        val taskA = tasks.create(TaskDraft("Write case study", goalId = goalId))
        tasks.create(TaskDraft("Take screenshots", goalId = goalId))
        tasks.complete(taskA)

        val goal = goals.observeGoal(goalId).first()!!
        val linked = tasks.observeTasks().first().filter { it.goalId == goalId }
        assertEquals(2, linked.size)
        val progress = GoalProgress.of(goal, linked)
        assertEquals(1, progress.done)
        assertEquals(3, progress.total)

        goals.delete(goalId)
        assertNull(goals.observeGoal(goalId).first())
        val left = tasks.observeTasks().first()
        assertEquals(2, left.size)
        assertTrue(left.all { it.goalId == null })
    }

    @Test
    fun taskEditKeepsGoalLink() = runTest {
        val goalId = goals.create(GoalDraft("Portfolio"))
        val taskId = tasks.create(TaskDraft("Write case study", goalId = goalId))
        val draft = tasks.observeTask(taskId).first()!!.toDraft().copy(title = "Write two case studies")
        tasks.update(taskId, draft)
        assertEquals(goalId, tasks.observeTask(taskId).first()!!.goalId)
    }

    // ------------------------------------------------------------ habits

    @Test
    fun habitScheduleAndReminderRoundTrip() = runTest {
        val id = habits.create(
            HabitDraft(
                title = "Gym",
                schedule = HabitSchedule(HabitFrequency.WEEKDAYS, days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)),
                reminderTime = LocalTime.of(18, 30),
                colorArgb = 0xFF2E7D32.toInt(),
            ),
        )
        val habit = habits.observeHabit(id).first()!!
        assertEquals("Gym", habit.title)
        assertEquals(HabitFrequency.WEEKDAYS, habit.schedule.frequency)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY), habit.schedule.days)
        assertEquals(LocalTime.of(18, 30), habit.reminderTime)
        assertEquals(0xFF2E7D32.toInt(), habit.colorArgb)
        assertFalse(habit.archived)
    }

    @Test
    fun checkInsCanBeAddedTwiceAndRemoved() = runTest {
        val id = habits.create(HabitDraft("Read"))
        habits.setDone(id, today, true)
        habits.setDone(id, today, true) // second tap must not fail or duplicate
        habits.setDone(id, today.minusDays(1), true)
        assertEquals(setOf(today, today.minusDays(1)), habits.observeHabit(id).first()!!.checks)

        habits.setDone(id, today, false)
        assertEquals(setOf(today.minusDays(1)), habits.observeHabit(id).first()!!.checks)
    }

    @Test
    fun invalidHabitScheduleIsRejected() = runTest {
        try {
            habits.create(HabitDraft("Gym", schedule = HabitSchedule(HabitFrequency.WEEKDAYS, days = emptySet())))
            fail("expected InvalidHabitException")
        } catch (e: InvalidHabitException) {
            assertTrue(e.errors.isNotEmpty())
        }
    }

    @Test
    fun archiveAndDeleteHabit() = runTest {
        val id = habits.create(HabitDraft("Meditate"))
        habits.setDone(id, today, true)
        habits.setArchived(id, true)
        assertTrue(habits.observeHabit(id).first()!!.archived)
        habits.markReminderShown(id, clock.now())
        assertEquals(clock.now(), habits.observeHabit(id).first()!!.lastReminderAt)

        habits.delete(id)
        assertNull(habits.observeHabit(id).first())
    }

    // ------------------------------------------------------------ focus

    @Test
    fun focusSessionStartsAndFinishesEarly() = runTest {
        val taskId = tasks.create(TaskDraft("Essay"))
        val started = focus.start(FocusKind.FOCUS, 25, taskId)
        assertEquals(started, focus.observeRunning().first())

        clock.advance(10)
        val finished = focus.finishRunning(completed = false)!!
        assertEquals(clock.now(), finished.endedAt)
        assertFalse(finished.completed)
        assertNull(focus.observeRunning().first())
        assertEquals(taskId, focus.observeSessions().first().single().taskId)
    }

    @Test
    fun finishingLateIsCappedAtThePlannedEnd() = runTest {
        val started = focus.start(FocusKind.FOCUS, 25, null)
        clock.advance(40)
        val finished = focus.finishRunning(completed = true)!!
        assertEquals(started.plannedEnd, finished.endedAt)
        assertTrue(finished.completed)
    }

    @Test
    fun startingAgainClosesTheRunningSession() = runTest {
        focus.start(FocusKind.FOCUS, 25, null)
        clock.advance(30) // past the planned end: counts as completed
        focus.start(FocusKind.BREAK, 5, null)

        val sessions = focus.observeSessions().first()
        assertEquals(2, sessions.size)
        val (breakSession, focusSession) = sessions // newest first
        assertEquals(FocusKind.BREAK, breakSession.kind)
        assertNull(breakSession.endedAt)
        assertTrue(focusSession.completed)
        assertNotNull(focusSession.endedAt)
        assertEquals(FocusKind.BREAK, focus.finishRunning(completed = true)!!.kind)
        assertNull(focus.finishRunning(completed = true)) // nothing left running
    }

    @Test
    fun deletingTheTaskKeepsFocusHistory() = runTest {
        val taskId = tasks.create(TaskDraft("Essay"))
        focus.start(FocusKind.FOCUS, 25, taskId)
        focus.finishRunning(completed = false)
        tasks.delete(taskId)
        val session = focus.observeSessions().first().single()
        assertNull(session.taskId)
    }
}
