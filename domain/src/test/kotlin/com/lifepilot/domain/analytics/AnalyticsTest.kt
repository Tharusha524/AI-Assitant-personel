package com.lifepilot.domain.analytics

import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDose
import com.lifepilot.domain.lifestyle.SleepLog
import com.lifepilot.domain.lifestyle.WaterDrink
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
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
import java.time.ZonedDateTime

class AnalyticsTest {
    private val zone = ZoneId.of("Asia/Colombo")

    // Thursday 31 Dec 2026, 18:00. The week (Monday start) is 28 Dec – 3 Jan.
    private val now = ZonedDateTime.of(2026, 12, 31, 18, 0, 0, 0, zone)
    private val today = now.toLocalDate()
    private val monday = LocalDate.of(2026, 12, 28)

    private fun at(date: LocalDate, hour: Int = 10): Instant = date.atTime(hour, 0).atZone(zone).toInstant()

    private fun task(id: Long, done: LocalDate? = null, due: LocalDate? = null, status: TaskStatus? = null, postponed: Int = 0) = Task(
        id = id, title = "Task $id", description = "", category = null, priority = Priority.MEDIUM,
        status = status ?: if (done != null) TaskStatus.COMPLETED else TaskStatus.NOT_STARTED,
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, dueDate = due, dueTime = null, estimatedMinutes = null,
        completedAt = done?.let { at(it) }, reminderMinutesBefore = null, recurrence = null, postponedCount = postponed,
        subtasks = emptyList(), tags = emptyList(),
    )

    private fun habit(id: Long, schedule: HabitSchedule = HabitSchedule(), checks: Set<LocalDate>, created: LocalDate = monday.minusDays(30), archived: Boolean = false) =
        Habit(id, "Habit $id", schedule, null, null, at(created), archived, checks)

    private fun data(
        tasks: List<Task> = emptyList(),
        habits: List<Habit> = emptyList(),
        focus: List<FocusSession> = emptyList(),
        money: MoneyData? = null,
        water: List<WaterDrink> = emptyList(),
        sleep: List<SleepLog> = emptyList(),
        meds: List<Medication> = emptyList(),
        doses: List<MedicationDose> = emptyList(),
    ) = ReportData(tasks, habits, focus, money, water, emptyList(), sleep, meds, doses, LifestyleSettings())

    private fun week(d: ReportData, offset: Int = 0): PeriodReport {
        val range = DateRange.of(ReportPeriod.WEEK, today, DayOfWeek.MONDAY, offset)
        return PeriodReport.from(ReportPeriod.WEEK, range, range.previous(ReportPeriod.WEEK), now, DayOfWeek.MONDAY, d)
    }

    @Test
    fun rangesFollowTheFirstDayOfWeekAndMonths() {
        assertEquals(DateRange(monday, monday.plusDays(6)), DateRange.of(ReportPeriod.WEEK, today, DayOfWeek.MONDAY))
        val sundayStart = DateRange.of(ReportPeriod.WEEK, today, DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 12, 27), sundayStart.start)
        assertEquals(DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)), DateRange.of(ReportPeriod.MONTH, today, DayOfWeek.MONDAY, -1))
        // The month before March is the whole of February, not "minus 31 days".
        val march = DateRange.of(ReportPeriod.MONTH, LocalDate.of(2027, 3, 15), DayOfWeek.MONDAY)
        assertEquals(DateRange(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28)), march.previous(ReportPeriod.MONTH))
    }

    @Test
    fun tasksCountedOnTheDayDoneAndComparedWithTheSameDaysBefore() {
        val r = week(
            data(
                tasks = listOf(
                    task(1, done = monday, due = monday),
                    task(2, done = today, due = monday.plusDays(1)), // late
                    task(3, done = today),
                    task(4, done = monday.minusDays(7)), // last Monday: inside "before"
                    task(5, done = monday.minusDays(1)), // last Sunday: after the same 4 days, not compared
                    task(6, due = monday.plusDays(1), postponed = 2), // open and late
                    task(7, done = today, status = TaskStatus.CANCELLED),
                ),
            ),
        )
        assertEquals(3, r.tasks.completed)
        assertEquals(1, r.tasks.completedBefore)
        assertEquals(listOf(1, 0, 0, 2, 0, 0, 0), r.tasks.perDay)
        assertEquals(2, r.tasks.completedWithDue)
        assertEquals(1, r.tasks.onTime)
        assertEquals(50, r.tasks.onTimePercent)
        assertEquals(1, r.tasks.overdue)
        assertEquals(2, r.tasks.postponed)
        assertEquals(4, r.countedDays)
        assertTrue(r.isCurrent)
    }

    @Test
    fun dailyHabitDoesNotCountTodayUntilDone() {
        val h = habit(1, checks = setOf(monday, monday.plusDays(1), monday.plusDays(2)))
        val rate = week(data(habits = listOf(h))).habits.items.single()
        assertEquals(3, rate.done)
        assertEquals(3.0, rate.expected, 0.0)
        assertEquals(100, rate.percent)
    }

    @Test
    fun habitsStartWhenCreatedAndArchivedOnesAreLeftOut() {
        val newOne = habit(1, checks = setOf(today), created = today)
        val archived = habit(2, checks = setOf(monday), archived = true)
        val items = week(data(habits = listOf(newOne, archived))).habits.items
        assertEquals(1, items.size)
        assertEquals(1.0, items.single().expected, 0.0)
    }

    @Test
    fun someDaysHabitOnlyExpectsItsDays() {
        val h = habit(1, HabitSchedule(HabitFrequency.WEEKDAYS, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), checks = setOf(monday))
        val rate = week(data(habits = listOf(h))).habits.items.single()
        assertEquals(1, rate.done)
        assertEquals(2.0, rate.expected, 0.0)
        assertEquals(50, rate.percent)
    }

    @Test
    fun timesPerWeekTargetIsSpreadOverTheDaysSoFar() {
        val h = habit(1, HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 7), checks = setOf(monday, monday.plusDays(1)))
        val rate = week(data(habits = listOf(h))).habits.items.single()
        assertEquals(2, rate.done)
        assertEquals(4.0, rate.expected, 0.001)
        assertEquals(50, rate.percent)
        // A finished week expects the whole target; extra check-ins do not count twice.
        val last = habit(1, HabitSchedule(HabitFrequency.TIMES_PER_WEEK, timesPerWeek = 2), checks = (0L..6L).map { monday.minusDays(7 - it) }.toSet())
        val past = week(data(habits = listOf(last)), offset = -1).habits.items.single()
        assertEquals(2, past.done)
        assertEquals(2.0, past.expected, 0.001)
    }

    @Test
    fun focusCountsOnlyFocusTimeAndNamesTheTopTask() {
        val sessions = listOf(
            FocusSession(1, FocusKind.FOCUS, 3, at(monday), 25, at(monday).plusSeconds(25 * 60), true),
            FocusSession(2, FocusKind.BREAK, null, at(monday, 11), 5, at(monday, 11).plusSeconds(300), true),
            FocusSession(3, FocusKind.FOCUS, null, at(today, 9), 50, at(today, 9).plusSeconds(20 * 60), false),
        )
        val r = week(data(tasks = listOf(task(3)), focus = sessions))
        assertEquals(45L, r.focus.minutes)
        assertEquals(2, r.focus.sessions)
        assertEquals(25L, r.focus.perDay[0])
        assertEquals(listOf(TaskMinutes(3, "Task 3", 25)), r.focus.topTasks)
    }

    @Test
    fun moneyIsLeftOutWithoutACurrencyAndSumsSpendingWhenSet() {
        assertNull(week(data()).money)
        val food = MoneyCategory(1, "Food", EntryType.EXPENSE, null, 0)
        fun entry(id: Long, type: EntryType, amount: Long, date: LocalDate) = MoneyEntry(id, type, amount, 1, "", date, Instant.EPOCH)
        val money = MoneyData(
            listOf(
                entry(1, EntryType.EXPENSE, 500, monday),
                entry(2, EntryType.EXPENSE, 300, today),
                entry(3, EntryType.INCOME, 9000, today),
                entry(4, EntryType.EXPENSE, 1000, monday.minusDays(6)),
            ),
            listOf(food),
        )
        val m = week(data(money = money)).money!!
        assertEquals(800L, m.spent)
        assertEquals(1000L, m.spentBefore)
        assertEquals(9000L, m.income)
        assertEquals(food, m.byCategory.single().category)
    }

    @Test
    fun healthAveragesOverTheDaysCountedAndCountsDosesSinceAdded() {
        val water = listOf(WaterDrink(1, monday, 2000, at(monday)), WaterDrink(2, today, 1000, at(today)))
        val sleep = listOf(SleepLog(1, monday, LocalTime.of(23, 0), LocalTime.of(5, 0)), SleepLog(2, today, LocalTime.of(23, 0), LocalTime.of(6, 0)))
        // Added Tuesday 12:00: due at 08:00 and 20:00 each day after that, up to now (Thu 18:00).
        val med = Medication(1, "Vitamin", "", listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), true, at(monday.plusDays(1), 12), null)
        val doses = listOf(MedicationDose(1, 1, today, LocalTime.of(8, 0), at(today, 8)))
        val r = week(data(water = water, sleep = sleep, meds = listOf(med), doses = doses))
        assertEquals(750, r.health.waterAverageMl)
        assertEquals(1, r.health.waterGoalDays)
        assertEquals(390, r.health.sleepAverageMinutes)
        assertEquals(4, r.health.dosesDue) // Tue 20:00, Wed 08:00 and 20:00, Thu 08:00
        assertEquals(1, r.health.dosesTaken)
        assertEquals(150, r.health.exerciseTarget)
    }

    @Test
    fun highlightsAndEmptyWeek() {
        assertTrue(week(data()).isEmpty)
        assertTrue(week(data()).highlights().isEmpty())
        val r = week(
            data(
                tasks = listOf(task(1, done = today), task(2, done = today), task(3, done = monday)),
                habits = listOf(
                    habit(1, checks = setOf(monday, monday.plusDays(1), monday.plusDays(2))),
                    habit(2, checks = emptySet()),
                ),
            ),
        )
        assertFalse(r.isEmpty)
        val h = r.highlights()
        assertEquals(Highlight.TasksDone(3, 0), h.first())
        assertTrue(Highlight.BestDay(today, 2) in h)
        assertTrue(Highlight.StrongHabit("Habit 1", 100) in h)
        assertTrue(Highlight.WeakHabit("Habit 2", 0) in h)
    }

    @Test
    fun weeklyReportGoesOutOnTheLastEveningOfTheWeek() {
        // Monday start: the last day is Sunday 3 Jan.
        assertEquals(ZonedDateTime.of(2027, 1, 3, 19, 0, 0, 0, zone), WeeklyReport.nextAt(now, DayOfWeek.MONDAY))
        // Sunday start: the last day is Saturday 2 Jan.
        assertEquals(ZonedDateTime.of(2027, 1, 2, 19, 0, 0, 0, zone), WeeklyReport.nextAt(now, DayOfWeek.SUNDAY))
        // At or after 19:00 on the last day, the next one is a week later.
        val sundayEvening = ZonedDateTime.of(2027, 1, 3, 19, 0, 0, 0, zone)
        assertEquals(sundayEvening.plusWeeks(1), WeeklyReport.nextAt(sundayEvening, DayOfWeek.MONDAY))
        assertEquals(sundayEvening, WeeklyReport.nextAt(sundayEvening.minusMinutes(1), DayOfWeek.MONDAY))
    }

    @Test
    fun pastWeekIsCountedInFull() {
        val r = week(data(tasks = listOf(task(1, done = monday.minusDays(1)))), offset = -1)
        assertFalse(r.isCurrent)
        assertEquals(7, r.countedDays)
        assertEquals(1, r.tasks.completed)
    }
}
