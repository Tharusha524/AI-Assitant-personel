package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class HabitStatsTest {

    private val monday = LocalDate.of(2026, 12, 28)
    private val zone = ZoneId.of("Asia/Colombo")

    private fun habit(schedule: HabitSchedule = HabitSchedule(), checks: Set<LocalDate> = emptySet(), reminder: LocalTime? = null) =
        Habit(1, "Read", schedule, reminder, null, Instant.EPOCH, archived = false, checks = checks)

    private fun stats(h: Habit, today: LocalDate = monday, created: LocalDate = monday.minusDays(60)) =
        HabitStats.of(h, today, created, DayOfWeek.MONDAY)

    private fun daysBack(vararg n: Long) = n.map { monday.minusDays(it) }.toSet()

    @Test
    fun dailyStreakCountsDaysInARow() {
        val s = stats(habit(checks = daysBack(0, 1, 2, 4)))
        assertEquals(3, s.currentStreak)
        assertTrue(s.doneToday)
    }

    @Test
    fun todayNotDoneYetDoesNotBreakTheStreak() {
        val s = stats(habit(checks = daysBack(1, 2)))
        assertEquals(2, s.currentStreak)
        assertFalse(s.doneToday)
    }

    @Test
    fun aMissedDayEndsTheStreak() {
        assertEquals(0, stats(habit(checks = daysBack(2, 3, 4))).currentStreak)
    }

    @Test
    fun bestStreakRemembersTheLongestRun() {
        val s = stats(habit(checks = daysBack(0, 10, 11, 12, 13, 14)))
        assertEquals(1, s.currentStreak)
        assertEquals(5, s.bestStreak)
    }

    @Test
    fun weekdayHabitsSkipDaysOffTheSchedule() {
        // Monday, Wednesday, Friday. Done Mon 28, Fri 25, Wed 23; the weekend is ignored.
        val schedule = HabitSchedule(HabitFrequency.WEEKDAYS, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val s = stats(habit(schedule, daysBack(0, 3, 5)))
        assertEquals(3, s.currentStreak)
        assertTrue(s.scheduledToday)
        assertFalse(stats(habit(schedule), today = monday.plusDays(1)).scheduledToday)
    }

    @Test
    fun timesPerWeekCountsWeeksThatReachedTheTarget() {
        val schedule = HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 2)
        // Last week (21–27 Dec): 2 times. The week before: 3 times. This week: 1 so far.
        val checks = setOf(monday, monday.minusDays(2), monday.minusDays(5), monday.minusDays(8), monday.minusDays(9), monday.minusDays(10))
        val s = stats(habit(schedule, checks))
        assertEquals(2, s.currentStreak) // this week not reached yet, does not break
        assertEquals(1, s.doneThisWeek)
        assertTrue(s.scheduledToday) // target not met, so it is still wanted today
    }

    @Test
    fun timesPerWeekStreakIncludesThisWeekOnceMet() {
        val schedule = HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 1)
        val s = stats(habit(schedule, setOf(monday, monday.minusDays(3))))
        assertEquals(2, s.currentStreak)
    }

    @Test
    fun completionRateCoversTheLast30DaysSinceCreation() {
        // Created 10 days ago (11 days including today), done on 5 of the 10 past days; today not done.
        val s = stats(habit(checks = daysBack(1, 3, 5, 7, 9)), created = monday.minusDays(10))
        assertEquals(5f / 10f, s.completionRate, 0.001f)
        val withToday = stats(habit(checks = daysBack(0, 1, 3, 5, 7, 9)), created = monday.minusDays(10))
        assertEquals(6f / 11f, withToday.completionRate, 0.001f)
    }

    @Test
    fun newHabitHasZeroRateNotNaN() {
        val s = stats(habit(), created = monday)
        assertEquals(0f, s.completionRate)
        assertEquals(0, s.currentStreak)
    }

    @Test
    fun reminderSkipsDoneDaysAndDaysOff() {
        val now = monday.atTime(10, 0).atZone(zone)
        val at = { d: LocalDate, t: LocalTime -> d.atTime(t).atZone(zone).toInstant() }
        // 20:00 today.
        assertEquals(at(monday, LocalTime.of(20, 0)), habit(reminder = LocalTime.of(20, 0)).nextReminder(now, DayOfWeek.MONDAY))
        // 08:00 has passed today: tomorrow.
        assertEquals(at(monday.plusDays(1), LocalTime.of(8, 0)), habit(reminder = LocalTime.of(8, 0)).nextReminder(now, DayOfWeek.MONDAY))
        // Done today: tomorrow.
        assertEquals(
            at(monday.plusDays(1), LocalTime.of(20, 0)),
            habit(checks = setOf(monday), reminder = LocalTime.of(20, 0)).nextReminder(now, DayOfWeek.MONDAY),
        )
        // Weekdays Mon/Thu, done today: Thursday.
        val monThu = HabitSchedule(HabitFrequency.WEEKDAYS, setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        assertEquals(
            at(monday.plusDays(3), LocalTime.of(20, 0)),
            habit(monThu, setOf(monday), LocalTime.of(20, 0)).nextReminder(now, DayOfWeek.MONDAY),
        )
        assertNull(habit().nextReminder(now, DayOfWeek.MONDAY))
    }

    @Test
    fun weeklyTargetMetMeansNoReminderUntilNextWeek() {
        val now = monday.plusDays(2).atTime(10, 0).atZone(zone) // Wednesday
        val twice = HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 2)
        val h = habit(twice, setOf(monday, monday.plusDays(1)), LocalTime.of(20, 0))
        assertEquals(monday.plusDays(7).atTime(20, 0).atZone(zone).toInstant(), h.nextReminder(now, DayOfWeek.MONDAY))
    }

    @Test
    fun scheduleValidation() {
        assertFalse(HabitSchedule(HabitFrequency.WEEKDAYS).isValid)
        assertFalse(HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 0).isValid)
        assertTrue(HabitDraft(" ").normalized().validate().contains(HabitDraftError.TITLE_BLANK))
        assertTrue(HabitDraft("Walk", HabitSchedule(HabitFrequency.WEEKDAYS)).validate().contains(HabitDraftError.SCHEDULE_INVALID))
    }
}
