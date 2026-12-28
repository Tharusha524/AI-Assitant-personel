package com.lifepilot.domain.model

import com.lifepilot.domain.voice.CheckIn
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.CheckInMessage
import com.lifepilot.domain.voice.ReminderSpeech
import com.lifepilot.domain.voice.SpokenReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class CheckInTest {
    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 28) // a Monday
    private val nine = LocalTime.of(9, 0)

    private fun message(kind: CheckInKind, tasks: List<Task> = emptyList(), habits: List<Habit> = emptyList(), is24: Boolean = false): CheckInMessage =
        CheckIn.message(kind, tasks, habits, today, zone, DayOfWeek.MONDAY, is24)

    private fun done(id: Long, day: LocalDate = today) =
        testTask(id, status = TaskStatus.COMPLETED).copy(completedAt = day.atTime(10, 0).atZone(zone).toInstant())

    private fun habit(schedule: HabitSchedule = HabitSchedule(), checks: Set<LocalDate> = emptySet(), archived: Boolean = false) =
        Habit(1, "Read", schedule, null, null, today.minusDays(20).atStartOfDay(zone).toInstant(), archived, checks)

    @Test
    fun morningNamesTheFirstTaskAndCountsTheRest() {
        val tasks = listOf(testTask(1, due = today), testTask(2, due = today, time = nine), testTask(3, due = today.minusDays(1)), testTask(4, due = today.plusDays(1)))
        assertEquals("You have 2 tasks today. First: Task 2 at 9:00 AM. 1 task is overdue. You have 1 habit to do.", message(CheckInKind.MORNING, tasks, listOf(habit())).text)
        assertEquals("You have 1 task today: Task 2 at 09:00.", message(CheckInKind.MORNING, listOf(tasks[1]), is24 = true).text)
    }

    @Test
    fun anEmptyMorningStillComesButAnEmptyEveningDoesNot() {
        val morning = message(CheckInKind.MORNING)
        assertEquals("Nothing is planned for today yet.", morning.text)
        assertTrue(morning.worthSending)
        assertFalse(message(CheckInKind.EVENING).worthSending)
        assertFalse("yesterday's work is not today's", message(CheckInKind.EVENING, listOf(done(1, today.minusDays(1)))).worthSending)
    }

    @Test
    fun eveningTellsWhatIsDoneAndLeft() {
        assertEquals("You finished 2 tasks today. Well done.", message(CheckInKind.EVENING, listOf(done(1), done(2))).text)
        assertEquals(
            "You finished 1 task today. Well done. 1 task is still open: Task 2. 1 habit is not done yet.",
            message(CheckInKind.EVENING, listOf(done(1), testTask(2, due = today)), listOf(habit())).text,
        )
        assertEquals("2 tasks are still open. First: Task 2.", message(CheckInKind.EVENING, listOf(testTask(3, due = today), testTask(2, due = today.minusDays(1)))).text)
    }

    @Test
    fun onlyHabitsWantedTodayCount() {
        val tuesday = HabitSchedule(HabitFrequency.WEEKDAYS, setOf(DayOfWeek.TUESDAY))
        val onceAWeek = HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 1)
        val notToday = listOf(habit(tuesday), habit(checks = setOf(today)), habit(archived = true), habit(onceAWeek, setOf(today)))
        assertFalse(message(CheckInKind.EVENING, habits = notToday).worthSending)
        assertTrue(message(CheckInKind.EVENING, habits = listOf(habit(onceAWeek))).worthSending)
    }

    @Test
    fun taskNamesAreNotSaidWithTheAppLockOn() {
        for (kind in CheckInKind.entries) {
            val message = message(kind, listOf(testTask(7, due = today, time = nine), testTask(8, due = today)))
            val spoken = SpokenReminder.CheckIn(message)
            assertTrue("Task 7" in ReminderSpeech.text(spoken, hideDetails = false))
            assertFalse("Task 7" in ReminderSpeech.text(spoken, hideDetails = true))
            assertTrue("2 tasks" in ReminderSpeech.text(spoken, hideDetails = true))
        }
    }

    @Test
    fun theNextTimeIsTodayOrTomorrow() {
        val at = LocalTime.of(7, 30)
        assertEquals(today.atTime(at).atZone(zone), CheckIn.nextAt(today.atTime(7, 0).atZone(zone), at))
        assertEquals(today.plusDays(1).atTime(at).atZone(zone), CheckIn.nextAt(today.atTime(at).atZone(zone), at))
    }
}
