package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class GoalAndFocusTest {

    private val today = LocalDate.of(2026, 12, 28)

    private fun goal(status: GoalStatus = GoalStatus.ACTIVE, milestones: List<Boolean> = emptyList(), target: LocalDate? = null) = Goal(
        id = 7, title = "Degree project", description = "", targetDate = target, colorArgb = null, status = status,
        createdAt = Instant.EPOCH, completedAt = null,
        milestones = milestones.mapIndexed { i, done -> Milestone(i.toLong(), "M$i", null, done) },
    )

    @Test
    fun progressCountsMilestonesAndLinkedTasks() {
        val tasks = listOf(
            testTask(1, status = TaskStatus.COMPLETED).copy(goalId = 7),
            testTask(2).copy(goalId = 7),
            testTask(3, status = TaskStatus.CANCELLED).copy(goalId = 7), // left out
            testTask(4, status = TaskStatus.COMPLETED), // other goal
        )
        val p = GoalProgress.of(goal(milestones = listOf(true, false)), tasks)
        assertEquals(2, p.done)
        assertEquals(4, p.total)
        assertEquals(0.5f, p.fraction)
    }

    @Test
    fun emptyGoalIsZeroAndCompletedGoalIsFull() {
        assertEquals(0f, GoalProgress.of(goal(), emptyList()).fraction)
        assertEquals(1f, GoalProgress.of(goal(GoalStatus.COMPLETED, listOf(false)), emptyList()).fraction)
    }

    @Test
    fun overdueAndDaysLeft() {
        assertTrue(goal(target = today.minusDays(1)).isOverdue(today))
        assertFalse(goal(GoalStatus.COMPLETED, target = today.minusDays(1)).isOverdue(today))
        assertEquals(3L, goal(target = today.plusDays(3)).daysLeft(today))
    }

    @Test
    fun goalDraftValidation() {
        val d = GoalDraft("  Run a 10k ", milestones = listOf(MilestoneDraft(" 5k "), MilestoneDraft("  "))).normalized()
        assertEquals("Run a 10k", d.title)
        assertEquals(listOf("5k"), d.milestones.map { it.title })
        assertTrue(GoalDraft("").validate().contains(GoalDraftError.TITLE_BLANK))
    }

    private val start = Instant.parse("2026-12-28T04:00:00Z") // 09:30 in Colombo
    private val zone = ZoneId.of("Asia/Colombo")

    private fun session(kind: FocusKind = FocusKind.FOCUS, minutes: Int = 25, ended: Instant? = null, completed: Boolean = false, startAt: Instant = start, task: Long? = 1) =
        FocusSession(1, kind, task, startAt, minutes, ended, completed)

    @Test
    fun runningSessionCountsDown() {
        val s = session()
        val now = start.plus(Duration.ofMinutes(10))
        assertFalse(s.isFinished(now))
        assertEquals(Duration.ofMinutes(15), s.remaining(now))
        assertEquals(10L, s.actualMinutes(now))
    }

    @Test
    fun aSessionPastItsEndIsFinishedEvenWithoutAnEndTime() {
        val s = session()
        val later = start.plus(Duration.ofHours(2))
        assertTrue(s.isFinished(later))
        assertEquals(Duration.ZERO, s.remaining(later))
        assertEquals(25L, s.actualMinutes(later))
    }

    @Test
    fun stoppedEarlyCountsOnlyTheTimeSpent() {
        val s = session(ended = start.plus(Duration.ofMinutes(12)))
        assertEquals(12L, s.actualMinutes(start.plus(Duration.ofHours(1))))
    }

    @Test
    fun statsCountFocusNotBreaks() {
        val now = start.plus(Duration.ofHours(3))
        val sessions = listOf(
            session(completed = true, ended = start.plus(Duration.ofMinutes(25))),
            session(FocusKind.BREAK, 5, completed = true, ended = start.plus(Duration.ofMinutes(30))),
            session(minutes = 45, ended = start.plus(Duration.ofMinutes(50)), startAt = start.plus(Duration.ofMinutes(30))), // stopped after 20
            session(completed = true, startAt = start.minus(Duration.ofDays(2)), ended = start.minus(Duration.ofDays(2)).plus(Duration.ofMinutes(25)), task = 2),
        )
        val stats = FocusStats.of(sessions, now, zone, weekStart = today)
        assertEquals(45L, stats.todayMinutes)
        assertEquals(45L, stats.weekMinutes) // the one two days ago is last week (week starts today, Monday)
        assertEquals(1, stats.sessionsToday)
        assertEquals(mapOf(1L to 45L, 2L to 25L), FocusStats.minutesByTask(sessions, now))
    }
}
