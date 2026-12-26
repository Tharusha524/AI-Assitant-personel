package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayPlannerTest {

    private val monday = LocalDate.of(2026, 12, 28)
    private val rhythm = DayRhythm(
        wakeTime = LocalTime.of(7, 0),
        sleepTime = LocalTime.of(23, 0),
        workStart = LocalTime.of(9, 0),
        workEnd = LocalTime.of(17, 0),
    )
    private val beforeWaking = monday.atTime(6, 0)

    private fun settings(
        strategy: SchedulingStrategy = SchedulingStrategy.PRIORITY,
        breaks: Boolean = false,
        useWorkHours: Boolean = false,
        r: DayRhythm = rhythm,
    ) = PlanSettings(r, strategy, breaks, useWorkHours)

    private fun t(h: Int, m: Int = 0): LocalDateTime = monday.atTime(h, m)

    private fun DayPlan.slots() = suggested.map { Triple(it.task.id, it.start, it.end) }

    @Test
    fun fillsFreeTimeOutsideWorkHoursInPriorityOrder() {
        val tasks = listOf(
            testTask(1, priority = Priority.LOW, due = monday, estimate = 60),
            testTask(2, priority = Priority.URGENT, due = monday, estimate = 60),
            testTask(3, priority = Priority.HIGH, due = monday, estimate = 60),
        )
        val plan = DayPlanner.plan(tasks, monday, beforeWaking, settings())
        assertEquals(
            listOf(Triple(2L, t(7), t(8)), Triple(3L, t(8), t(9)), Triple(1L, t(17), t(18))),
            plan.slots(),
        )
        assertEquals(120 + 360, plan.freeMinutes)
        assertTrue(plan.unplanned.isEmpty())
    }

    @Test
    fun usesWorkHoursWhenAllowed() {
        val tasks = listOf(testTask(1, due = monday, estimate = 60), testTask(2, due = monday, estimate = 90))
        val plan = DayPlanner.plan(tasks, monday, beforeWaking, settings(useWorkHours = true))
        assertEquals(listOf(Triple(1L, t(7), t(8)), Triple(2L, t(8), t(9, 30))), plan.slots())
        assertEquals(16 * 60, plan.freeMinutes)
    }

    @Test
    fun weekendsUseWorkHoursByDefault() {
        assertFalse(DayPlanner.defaultUseWorkHours(monday))
        assertTrue(DayPlanner.defaultUseWorkHours(monday.plusDays(5)))
        assertTrue(DayPlanner.defaultUseWorkHours(monday.plusDays(6)))
    }

    @Test
    fun worksAroundTasksThatAlreadyHaveATime() {
        val appointment = testTask(9, due = monday, time = LocalTime.of(7, 30), estimate = 60)
        val tasks = listOf(appointment, testTask(1, due = monday, estimate = 30), testTask(2, due = monday, estimate = 45))
        val plan = DayPlanner.plan(tasks, monday, beforeWaking, settings())
        assertEquals(listOf(Triple(1L, t(7), t(7, 30)), Triple(2L, t(17), t(17, 45))), plan.slots())
        val fixed = plan.blocks.filterIsInstance<PlanBlock.Fixed>().single()
        assertEquals(9L, fixed.task.id)
        assertEquals(t(8, 30), fixed.end)
    }

    @Test
    fun smallTasksFillGapsTheBigOnesCannotUse() {
        val tasks = listOf(
            testTask(1, priority = Priority.URGENT, due = monday, estimate = 150),
            testTask(2, priority = Priority.LOW, due = monday, estimate = 15),
        )
        val plan = DayPlanner.plan(tasks, monday, beforeWaking, settings())
        assertEquals(listOf(Triple(2L, t(7), t(7, 15)), Triple(1L, t(17), t(19, 30))), plan.slots())
    }

    @Test
    fun planningTodayStartsAfterNowRoundedToFiveMinutes() {
        val plan = DayPlanner.plan(listOf(testTask(1, due = monday)), monday, monday.atTime(17, 3, 20), settings())
        assertEquals(listOf(Triple(1L, t(17, 5), t(17, 35))), plan.slots())
        assertEquals(355, plan.freeMinutes)
    }

    @Test
    fun breaksAreAddedBetweenLongRunsOfWork() {
        val tasks = (1L..3L).map { testTask(it, due = monday, estimate = 60) }
        val plan = DayPlanner.plan(tasks, monday, monday.atTime(16, 0), settings(breaks = true))
        val kinds = plan.blocks.map { block ->
            when (block) {
                is PlanBlock.Suggested -> "task ${block.start.toLocalTime()}"
                is PlanBlock.Break -> "break ${block.start.toLocalTime()}"
                is PlanBlock.Fixed -> "fixed"
            }
        }
        assertEquals(listOf("task 17:00", "break 18:00", "task 18:15", "break 19:15", "task 19:30"), kinds)
    }

    @Test
    fun shortTasksRunTogetherUpToTheFocusLimit() {
        val tasks = (1L..4L).map { testTask(it, due = monday, estimate = 30) }
        val plan = DayPlanner.plan(tasks, monday, monday.atTime(16, 0), settings(breaks = true))
        assertEquals(listOf(t(17), t(17, 30), t(18), t(18, 45)), plan.suggested.map { it.start })
        assertEquals(1, plan.blocks.count { it is PlanBlock.Break })
    }

    @Test
    fun unplannedTasksSayWhy() {
        val tasks = listOf(
            testTask(1, priority = Priority.URGENT, due = monday, estimate = 400),
            testTask(2, priority = Priority.HIGH, due = monday, estimate = 360),
            testTask(3, priority = Priority.LOW, due = monday, estimate = 120),
        )
        val plan = DayPlanner.plan(tasks, monday, monday.atTime(12, 0), settings())
        assertEquals(listOf(2L), plan.suggested.map { it.task.id })
        assertEquals(
            listOf(1L to UnplannedReason.TOO_LONG, 3L to UnplannedReason.NO_TIME_LEFT),
            plan.unplanned.map { it.task.id to it.reason },
        )
    }

    @Test
    fun choosesWhichTasksCanBeMoved() {
        val tasks = listOf(
            testTask(1, due = monday),
            testTask(2, due = monday.minusDays(2)),
            testTask(3, due = monday.minusDays(1), time = LocalTime.of(8, 0)), // overdue, had a time
            testTask(4), // undated
            testTask(5, due = monday.plusDays(7)),
            testTask(6, due = monday.plusDays(8)), // too far ahead
            testTask(7, due = monday.plusDays(2), time = LocalTime.of(10, 0)), // appointment later
            testTask(8, due = monday, status = TaskStatus.COMPLETED),
        )
        val plan = DayPlanner.plan(tasks, monday, beforeWaking, settings(strategy = SchedulingStrategy.DEADLINE))
        assertEquals(listOf(2L, 3L, 1L, 5L, 4L), plan.suggested.map { it.task.id })
    }

    @Test
    fun deadlineStrategyPutsNearestDueDatesFirst() {
        val tasks = listOf(
            testTask(1, priority = Priority.URGENT, due = monday.plusDays(5)),
            testTask(2, priority = Priority.LOW, due = monday),
        )
        assertEquals(listOf(2L, 1L), DayPlanner.rank(tasks, monday, SchedulingStrategy.DEADLINE).map { it.id })
        assertEquals(listOf(1L, 2L), DayPlanner.rank(tasks, monday, SchedulingStrategy.PRIORITY).map { it.id })
    }

    @Test
    fun balancedMixesImportanceAndDeadline() {
        val tasks = listOf(
            testTask(1, priority = Priority.HIGH, due = monday.plusDays(6)), // 30 + 5
            testTask(2, priority = Priority.MEDIUM, due = monday), // 20 + 30
            testTask(3, priority = Priority.URGENT), // 40
            testTask(4, priority = Priority.LOW, due = monday.plusDays(1)), // 10 + 20
        )
        assertEquals(listOf(2L, 3L, 1L, 4L), DayPlanner.rank(tasks, monday, SchedulingStrategy.BALANCED).map { it.id })
    }

    @Test
    fun aDayThatCrossesMidnightPlansIntoTheNextDate() {
        val nightOwl = DayRhythm(
            wakeTime = LocalTime.of(12, 0),
            sleepTime = LocalTime.of(2, 0),
            workStart = LocalTime.of(13, 0),
            workEnd = LocalTime.of(23, 30),
        )
        val tasks = listOf(testTask(1, due = monday, estimate = 60), testTask(2, due = monday, estimate = 120))
        val plan = DayPlanner.plan(tasks, monday, beforeWaking, settings(r = nightOwl))
        assertEquals(
            listOf(Triple(1L, t(12), t(13)), Triple(2L, t(23, 30), monday.plusDays(1).atTime(1, 30))),
            plan.slots(),
        )
    }

    @Test
    fun nothingIsPlannedAfterBedtime() {
        val plan = DayPlanner.plan(listOf(testTask(1, due = monday)), monday, monday.atTime(23, 30), settings())
        assertTrue(plan.suggested.isEmpty())
        assertEquals(0, plan.freeMinutes)
        assertEquals(UnplannedReason.TOO_LONG, plan.unplanned.single().reason)
    }

    @Test
    fun samePlanEveryTime() {
        val tasks = (1L..20L).map { testTask(it, priority = Priority.entries[(it % 4).toInt()], due = monday, estimate = 15 * (1 + (it % 4).toInt())) }
        val first = DayPlanner.plan(tasks, monday, beforeWaking, settings(strategy = SchedulingStrategy.BALANCED, breaks = true))
        val second = DayPlanner.plan(tasks.reversed(), monday, beforeWaking, settings(strategy = SchedulingStrategy.BALANCED, breaks = true))
        assertEquals(first, second)
    }
}
