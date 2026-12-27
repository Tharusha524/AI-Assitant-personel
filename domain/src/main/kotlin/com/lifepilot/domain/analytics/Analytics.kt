package com.lifepilot.domain.analytics

import com.lifepilot.domain.finance.CategoryTotal
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.lifestyle.ExerciseSession
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDose
import com.lifepilot.domain.lifestyle.SleepLog
import com.lifepilot.domain.lifestyle.WaterDrink
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitFrequency
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

enum class ReportPeriod { WEEK, MONTH }

/** Days [start]..[end], both included. */
data class DateRange(val start: LocalDate, val end: LocalDate) {
    val days: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt().coerceAtLeast(0)

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    fun dates(): List<LocalDate> = (0 until days).map { start.plusDays(it.toLong()) }

    companion object {
        /** [offset] 0 is the week or month containing [today], -1 the one before, and so on. */
        fun of(period: ReportPeriod, today: LocalDate, firstDayOfWeek: DayOfWeek, offset: Int = 0): DateRange = when (period) {
            ReportPeriod.WEEK -> {
                val start = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)).plusWeeks(offset.toLong())
                DateRange(start, start.plusDays(6))
            }
            ReportPeriod.MONTH -> {
                val month = YearMonth.from(today).plusMonths(offset.toLong())
                DateRange(month.atDay(1), month.atEndOfMonth())
            }
        }
    }
}

/** Everything a report is worked out from. Lists may hold more than the period; extra is ignored. */
data class ReportData(
    val tasks: List<Task>,
    val habits: List<Habit>,
    val focus: List<FocusSession>,
    /** Null when the user has not set up money (no currency yet). */
    val money: MoneyData?,
    val water: List<WaterDrink>,
    val exercise: List<ExerciseSession>,
    val sleep: List<SleepLog>,
    val medications: List<Medication>,
    val doses: List<MedicationDose>,
    val lifestyle: LifestyleSettings,
)

data class MoneyData(val entries: List<MoneyEntry>, val categories: List<MoneyCategory>)

data class CategoryCount(val category: Category?, val count: Int)

data class TaskSummary(
    val completed: Int,
    /** Completed in the same number of days at the start of the period before. */
    val completedBefore: Int,
    /** Per day of the period; days after today are 0. */
    val perDay: List<Int>,
    /** Completed tasks that had a due date, and how many of those were done by it. */
    val completedWithDue: Int,
    val onTime: Int,
    /** Due in the period, still open, and already late. */
    val overdue: Int,
    /** Times tasks due in the period were moved later. */
    val postponed: Int,
    val byCategory: List<CategoryCount>,
) {
    val onTimePercent: Int? get() = if (completedWithDue > 0) onTime * 100 / completedWithDue else null
}

/** One habit's record in the period. [expected] can be a fraction for "times per week" habits. */
data class HabitRate(val habitId: Long, val title: String, val colorArgb: Int?, val done: Int, val expected: Double) {
    val percent: Int get() = if (expected <= 0.0) 0 else (minOf(1.0, done / expected) * 100).roundToInt()
}

data class HabitSummary(val items: List<HabitRate>, val percentBefore: Int?) {
    val percent: Int? get() = overall(items)

    companion object {
        internal fun overall(items: List<HabitRate>): Int? {
            val expected = items.sumOf { it.expected }
            if (expected <= 0.0) return null
            val done = items.sumOf { minOf(it.done.toDouble(), it.expected) }
            return (done / expected * 100).roundToInt()
        }
    }
}

data class TaskMinutes(val taskId: Long, val title: String, val minutes: Long)

data class FocusSummary(
    val minutes: Long,
    val minutesBefore: Long,
    val perDay: List<Long>,
    val sessions: Int,
    /** Tasks with the most focus time, at most three. */
    val topTasks: List<TaskMinutes>,
)

data class MoneySummary(
    val spent: Long,
    val spentBefore: Long,
    val income: Long,
    val perDay: List<Long>,
    val byCategory: List<CategoryTotal>,
)

data class HealthSummary(
    /** Average a day over the days counted so far, including days with nothing logged. */
    val waterAverageMl: Int,
    val waterGoalMl: Int,
    val waterGoalDays: Int,
    val exerciseMinutes: Int,
    /** The weekly target spread over the period's length. */
    val exerciseTarget: Int,
    val sleepAverageMinutes: Int?,
    val sleepNights: Int,
    val dosesTaken: Int,
    val dosesDue: Int,
) {
    val hasData: Boolean get() = waterAverageMl > 0 || exerciseMinutes > 0 || sleepNights > 0 || dosesDue > 0
}

/** One thing worth telling about the period, most useful first. The UI turns it into words. */
sealed interface Highlight {
    data class TasksDone(val count: Int, val before: Int) : Highlight
    data class BestDay(val date: LocalDate, val tasks: Int) : Highlight
    data class FocusTime(val minutes: Long, val before: Long) : Highlight
    data class StrongHabit(val title: String, val percent: Int) : Highlight
    data class WeakHabit(val title: String, val percent: Int) : Highlight
    data class Spending(val amount: Long, val before: Long) : Highlight
    data class WaterGoal(val days: Int, val of: Int) : Highlight
    data class ShortSleep(val averageMinutes: Int) : Highlight
    data class Overdue(val count: Int) : Highlight
}

/**
 * A week or month of the user's own data: tasks, habits, focus, money and health. Pure: the same
 * data and time always give the same report. Comparisons use the same number of days at the start
 * of the period before, so a half-finished week is not compared with a whole one.
 */
data class PeriodReport(
    val period: ReportPeriod,
    val range: DateRange,
    /** The last day counted: today for the current period, else the period's end. */
    val countedTo: LocalDate,
    val today: LocalDate,
    val tasks: TaskSummary,
    val habits: HabitSummary,
    val focus: FocusSummary,
    val money: MoneySummary?,
    val health: HealthSummary,
) {
    val countedDays: Int get() = if (countedTo.isBefore(range.start)) 0 else DateRange(range.start, countedTo).days
    val isCurrent: Boolean get() = today in range

    /** True when nothing at all was recorded, so the screen can say so instead of showing zeros. */
    val isEmpty: Boolean
        get() = tasks.completed == 0 && tasks.overdue == 0 && habits.items.none { it.done > 0 } && focus.minutes == 0L &&
            (money == null || money.spent == 0L && money.income == 0L) && !health.hasData

    fun highlights(): List<Highlight> = buildList {
        if (tasks.completed > 0 || tasks.completedBefore > 0) add(Highlight.TasksDone(tasks.completed, tasks.completedBefore))
        if (tasks.overdue > 0) add(Highlight.Overdue(tasks.overdue))
        val best = tasks.perDay.withIndex().maxByOrNull { it.value }
        if (best != null && best.value >= BEST_DAY_MIN) add(Highlight.BestDay(range.start.plusDays(best.index.toLong()), best.value))
        if (focus.minutes > 0 || focus.minutesBefore > 0) add(Highlight.FocusTime(focus.minutes, focus.minutesBefore))
        habits.items.filter { it.expected >= HABIT_MIN_EXPECTED }.let { rated ->
            rated.maxByOrNull { it.percent }?.takeIf { it.percent >= STRONG_HABIT }?.let { add(Highlight.StrongHabit(it.title, it.percent)) }
            rated.minByOrNull { it.percent }?.takeIf { it.percent < WEAK_HABIT }?.let { add(Highlight.WeakHabit(it.title, it.percent)) }
        }
        money?.takeIf { it.spent > 0 || it.spentBefore > 0 }?.let { add(Highlight.Spending(it.spent, it.spentBefore)) }
        if (health.waterAverageMl > 0) add(Highlight.WaterGoal(health.waterGoalDays, countedDays))
        health.sleepAverageMinutes?.takeIf { it < SHORT_SLEEP_MINUTES && health.sleepNights >= SLEEP_MIN_NIGHTS }
            ?.let { add(Highlight.ShortSleep(it)) }
    }

    companion object {
        const val BEST_DAY_MIN = 2
        const val STRONG_HABIT = 80
        const val WEAK_HABIT = 50
        const val HABIT_MIN_EXPECTED = 2.0
        const val SHORT_SLEEP_MINUTES = 7 * 60
        const val SLEEP_MIN_NIGHTS = 3
        const val TOP_TASKS = 3

        fun from(period: ReportPeriod, range: DateRange, previous: DateRange, now: ZonedDateTime, firstDayOfWeek: DayOfWeek, data: ReportData): PeriodReport {
            val today = now.toLocalDate()
            val countedTo = minOf(range.end, today)
            val counted = DateRange(range.start, countedTo)
            val before = DateRange(previous.start, minOf(previous.end, previous.start.plusDays(maxOf(counted.days, 1) - 1L)))
            return PeriodReport(
                period = period,
                range = range,
                countedTo = countedTo,
                today = today,
                tasks = tasks(data.tasks, range, counted, before, now),
                habits = HabitSummary(
                    items = habitRates(data.habits, counted, today, firstDayOfWeek, now),
                    percentBefore = HabitSummary.overall(habitRates(data.habits, before, today, firstDayOfWeek, now)),
                ),
                focus = focus(data.focus, data.tasks, range, counted, before, now),
                money = data.money?.let { money(it, range, counted, before) },
                health = health(data, range, counted, now),
            )
        }

        private fun tasks(all: List<Task>, range: DateRange, counted: DateRange, before: DateRange, now: ZonedDateTime): TaskSummary {
            val zone = now.zone
            fun doneOn(t: Task): LocalDate? = t.completedAt?.takeIf { t.status == TaskStatus.COMPLETED }?.atZone(zone)?.toLocalDate()
            val done = all.filter { doneOn(it)?.let { d -> d in counted } == true }
            val perDay = IntArray(range.days)
            done.forEach { perDay[ChronoUnit.DAYS.between(range.start, doneOn(it)!!).toInt()]++ }
            val withDue = done.filter { it.dueDate != null }
            val dueHere = all.filter { it.dueDate?.let { d -> d in range } == true }
            return TaskSummary(
                completed = done.size,
                completedBefore = all.count { doneOn(it)?.let { d -> d in before } == true },
                perDay = perDay.toList(),
                completedWithDue = withDue.size,
                onTime = withDue.count { !doneOn(it)!!.isAfter(it.dueDate) },
                overdue = dueHere.count { it.isOverdue(now.toLocalDate(), now.toLocalTime()) },
                postponed = dueHere.sumOf { it.postponedCount },
                byCategory = done.groupBy { it.category }.map { (c, list) -> CategoryCount(c, list.size) }.sortedByDescending { it.count },
            )
        }

        /**
         * Done against expected for each habit that is not archived. Today counts only once it is
         * done, so the morning does not look like a miss. "Times per week" targets are spread over
         * the days counted in each week.
         */
        internal fun habitRates(habits: List<Habit>, window: DateRange, today: LocalDate, firstDayOfWeek: DayOfWeek, now: ZonedDateTime): List<HabitRate> =
            habits.filter { !it.archived }.mapNotNull { habit ->
                val created = habit.createdAt.atZone(now.zone).toLocalDate()
                val start = maxOf(window.start, minOf(created, habit.checks.minOrNull() ?: created))
                val end = minOf(window.end, today)
                if (start.isAfter(end)) return@mapNotNull null
                val checks = habit.checks
                when (habit.schedule.frequency) {
                    HabitFrequency.DAILY, HabitFrequency.WEEKDAYS -> {
                        var expected = 0
                        var done = 0
                        DateRange(start, end).dates().forEach { d ->
                            if (!habit.schedule.isScheduledOn(d)) return@forEach
                            val isDone = d in checks
                            if (d == today && !isDone) return@forEach
                            expected++
                            if (isDone) done++
                        }
                        HabitRate(habit.id, habit.title, habit.colorArgb, done, expected.toDouble())
                    }
                    HabitFrequency.TIMES_PER_WEEK -> {
                        val target = habit.schedule.timesPerWeek
                        var weekStart = start.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
                        var expected = 0.0
                        var done = 0
                        while (!weekStart.isAfter(end)) {
                            val part = DateRange(maxOf(weekStart, start), minOf(weekStart.plusDays(6), end))
                            expected += target * part.days / 7.0
                            done += minOf(target, checks.count { it in part })
                            weekStart = weekStart.plusWeeks(1)
                        }
                        HabitRate(habit.id, habit.title, habit.colorArgb, done, expected)
                    }
                }
            }.sortedByDescending { it.percent }

        private fun focus(sessions: List<FocusSession>, tasks: List<Task>, range: DateRange, counted: DateRange, before: DateRange, now: ZonedDateTime): FocusSummary {
            val instant = now.toInstant()
            val focus = sessions.filter { it.kind == FocusKind.FOCUS }
            fun day(s: FocusSession) = s.startedAt.atZone(now.zone).toLocalDate()
            val here = focus.filter { day(it) in counted }
            val perDay = LongArray(range.days)
            here.forEach { perDay[ChronoUnit.DAYS.between(range.start, day(it)).toInt()] += it.actualMinutes(instant) }
            val titles = tasks.associate { it.id to it.title }
            val top = here.filter { it.taskId != null && it.taskId in titles }
                .groupBy { it.taskId!! }
                .map { (id, list) -> TaskMinutes(id, titles.getValue(id), list.sumOf { it.actualMinutes(instant) }) }
                .filter { it.minutes > 0 }
                .sortedByDescending { it.minutes }
                .take(TOP_TASKS)
            return FocusSummary(
                minutes = perDay.sum(),
                minutesBefore = focus.filter { day(it) in before }.sumOf { it.actualMinutes(instant) },
                perDay = perDay.toList(),
                sessions = here.count { it.actualMinutes(instant) > 0 },
                topTasks = top,
            )
        }

        private fun money(data: MoneyData, range: DateRange, counted: DateRange, before: DateRange): MoneySummary {
            val byId = data.categories.associateBy { it.id }
            val expenses = data.entries.filter { it.type == EntryType.EXPENSE }
            val here = expenses.filter { it.date in counted }
            val perDay = LongArray(range.days)
            here.forEach { perDay[ChronoUnit.DAYS.between(range.start, it.date).toInt()] += it.amount }
            return MoneySummary(
                spent = here.sumOf { it.amount },
                spentBefore = expenses.filter { it.date in before }.sumOf { it.amount },
                income = data.entries.filter { it.type == EntryType.INCOME && it.date in counted }.sumOf { it.amount },
                perDay = perDay.toList(),
                byCategory = here.groupBy { it.categoryId?.let(byId::get) }
                    .map { (c, list) -> CategoryTotal(c, list.sumOf { it.amount }) }
                    .sortedByDescending { it.amount },
            )
        }

        private fun health(data: ReportData, range: DateRange, counted: DateRange, now: ZonedDateTime): HealthSummary {
            val settings = data.lifestyle
            val days = counted.days
            val waterByDay = data.water.filter { it.date in counted }.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.amountMl } }
            val sleep = data.sleep.filter { it.date in counted }
            val (due, taken) = doses(data.medications, data.doses, counted, now)
            return HealthSummary(
                waterAverageMl = if (days > 0) waterByDay.values.sum() / days else 0,
                waterGoalMl = settings.waterGoalMl,
                waterGoalDays = waterByDay.values.count { it >= settings.waterGoalMl },
                exerciseMinutes = data.exercise.filter { it.date in counted }.sumOf { it.minutes },
                exerciseTarget = (settings.exerciseWeeklyMinutes * range.days / 7.0).roundToInt(),
                sleepAverageMinutes = sleep.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.minutes } / l.size },
                sleepNights = sleep.size,
                dosesTaken = taken,
                dosesDue = due,
            )
        }

        /** Doses of active medicines due so far in [counted] (since each was added), and how many were taken. */
        private fun doses(meds: List<Medication>, doses: List<MedicationDose>, counted: DateRange, now: ZonedDateTime): Pair<Int, Int> {
            var due = 0
            var taken = 0
            val takenSet = doses.map { Triple(it.medicationId, it.date, it.time) }.toSet()
            meds.filter { it.active }.forEach { med ->
                val added = med.createdAt.atZone(now.zone)
                counted.dates().forEach { d ->
                    med.times.forEach { t ->
                        val at = d.atTime(t).atZone(now.zone)
                        if (at.isBefore(added) || at.isAfter(now)) return@forEach
                        due++
                        if (Triple(med.id, d, t) in takenSet) taken++
                    }
                }
            }
            return due to taken
        }
    }
}

/** The period just before [range]: the previous week, or the whole previous month. */
fun DateRange.previous(period: ReportPeriod): DateRange = when (period) {
    ReportPeriod.WEEK -> DateRange(start.minusWeeks(1), end.minusWeeks(1))
    ReportPeriod.MONTH -> YearMonth.from(start).minusMonths(1).let { DateRange(it.atDay(1), it.atEndOfMonth()) }
}
