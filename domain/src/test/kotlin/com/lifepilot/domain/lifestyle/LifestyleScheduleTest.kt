package com.lifepilot.domain.lifestyle

import com.lifepilot.domain.model.DayRhythm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class LifestyleScheduleTest {
    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 27)
    private fun at(day: LocalDate, h: Int, m: Int = 0) = day.atTime(h, m).atZone(zone)
    private val rhythm = DayRhythm(wakeTime = LocalTime.of(7, 0), sleepTime = LocalTime.of(23, 0))

    @Test
    fun waterRemindersComeEveryFewHoursWhileAwake() {
        val next = { now: java.time.ZonedDateTime -> LifestyleSchedule.nextWaterReminder(now, rhythm, 2) { false } }
        assertEquals(at(today, 9).toInstant(), next(at(today, 7, 30)))
        assertEquals(at(today, 11).toInstant(), next(at(today, 9)))
        // 23:00 is bedtime: the last one is 21:00, then tomorrow at 09:00.
        assertEquals(at(today.plusDays(1), 9).toInstant(), next(at(today, 21, 10)))
    }

    @Test
    fun waterRemindersStopOnceTheGoalIsReached() {
        val next = LifestyleSchedule.nextWaterReminder(at(today, 10), rhythm, 2) { it == today }
        assertEquals(at(today.plusDays(1), 9).toInstant(), next)
    }

    @Test
    fun aLateBedtimeKeepsYesterdaysWaterRemindersGoing() {
        val night = DayRhythm(wakeTime = LocalTime.of(10, 0), sleepTime = LocalTime.of(2, 0))
        // Woke at 10:00 yesterday, awake until 02:00: reminder at 00:00 (14 hours after waking).
        val next = LifestyleSchedule.nextWaterReminder(at(today, 0).minusMinutes(30), night, 2) { false }
        assertEquals(at(today, 0).toInstant(), next)
    }

    @Test
    fun noWaterRemindersWhenOff() {
        assertNull(LifestyleSchedule.nextWaterReminder(at(today, 10), rhythm, 0) { false })
    }

    @Test
    fun bedtimeReminderIsBeforeBedtimeEveryDay() {
        assertEquals(at(today, 22, 30).toInstant(), LifestyleSchedule.nextBedtimeReminder(at(today, 20), LocalTime.of(23, 0), 30))
        assertEquals(at(today.plusDays(1), 22, 30).toInstant(), LifestyleSchedule.nextBedtimeReminder(at(today, 22, 31), LocalTime.of(23, 0), 30))
        // Bedtime 00:15, reminder 60 minutes before: 23:15 the evening before.
        assertEquals(at(today, 23, 15).toInstant(), LifestyleSchedule.nextBedtimeReminder(at(today, 20), LocalTime.of(0, 15), 60))
    }

    private fun med(vararg times: LocalTime, active: Boolean = true) =
        Medication(1, "Vitamin D", "1 tablet", times.toList(), active, Instant.EPOCH, null)

    @Test
    fun nextDoseSkipsTakenOnesAndRollsToTomorrow() {
        val m = med(LocalTime.of(8, 0), LocalTime.of(20, 0))
        assertEquals(LocalTime.of(20, 0), LifestyleSchedule.nextDose(at(today, 9), m) { _, _ -> false }?.time)
        val tomorrow = LifestyleSchedule.nextDose(at(today, 9), m) { d, t -> d == today && t == LocalTime.of(20, 0) }
        assertEquals(today.plusDays(1), tomorrow?.date)
        assertEquals(LocalTime.of(8, 0), tomorrow?.time)
        assertNull(LifestyleSchedule.nextDose(at(today, 9), med(LocalTime.of(8, 0), active = false)) { _, _ -> false })
    }

    @Test
    fun missedDoseIsTheLastUntakenOneInTheWindow() {
        val m = med(LocalTime.of(8, 0), LocalTime.of(9, 0))
        val missed = LifestyleSchedule.missedDose(at(today, 7, 30), at(today, 9, 30), m) { _, _ -> false }
        assertEquals(LocalTime.of(9, 0), missed?.time)
        assertNull(LifestyleSchedule.missedDose(at(today, 7, 30), at(today, 9, 30), m) { _, t -> t == LocalTime.of(9, 0) || t == LocalTime.of(8, 0) })
    }

    @Test
    fun statsAddUpTheRightDays() {
        val drinks = listOf(WaterDrink(1, today, 250, Instant.EPOCH), WaterDrink(2, today, 500, Instant.EPOCH), WaterDrink(3, today.minusDays(1), 250, Instant.EPOCH))
        assertEquals(750, LifestyleStats.waterOn(today, drinks))
        // 27 Dec 2026 is a Sunday; with Monday first the week is 21..27 Dec.
        val week = LifestyleStats.weekOf(today, DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 12, 21), week.start)
        val sessions = listOf(
            ExerciseSession(1, today, ExerciseKind.WALK, 30, "", Instant.EPOCH),
            ExerciseSession(2, LocalDate.of(2026, 12, 20), ExerciseKind.RUN, 40, "", Instant.EPOCH),
        )
        assertEquals(30, LifestyleStats.exerciseMinutes(week, sessions))
        val logs = listOf(SleepLog(1, today, LocalTime.of(23, 0), LocalTime.of(7, 0)), SleepLog(2, today.minusDays(1), LocalTime.of(0, 0), LocalTime.of(6, 0)))
        assertEquals(480, logs[0].minutes)
        assertEquals(420, LifestyleStats.averageSleepMinutes(today.minusDays(6), logs))
    }

    @Test
    fun medicationDraftIsCleanedAndChecked() {
        val d = MedicationDraft("  Metformin ", " 500 mg ", listOf(LocalTime.of(20, 0), LocalTime.of(8, 0), LocalTime.of(8, 0))).normalized()
        assertEquals("Metformin", d.name)
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), d.times)
        assertEquals(emptyList<MedicationError>(), d.validate())
        assertEquals(listOf(MedicationError.NAME_BLANK, MedicationError.NO_TIMES), MedicationDraft().validate())
    }
}
