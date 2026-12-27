package com.lifepilot.domain.lifestyle

import com.lifepilot.domain.model.DayRhythm
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * The user's lifestyle targets and reminders. Part of [com.lifepilot.domain.model.UserPreferences];
 * the sleep schedule itself is the day rhythm's wake and sleep times, so it is set in one place.
 */
data class LifestyleSettings(
    val waterGoalMl: Int = DEFAULT_WATER_GOAL_ML,
    val glassMl: Int = DEFAULT_GLASS_ML,
    /** Remind to drink every this many hours while awake; null = off. */
    val waterReminderHours: Int? = null,
    val exerciseWeeklyMinutes: Int = DEFAULT_EXERCISE_WEEKLY_MINUTES,
    /** Remind this many minutes before bedtime; null = off. */
    val bedtimeReminderMinutes: Int? = null,
) {
    companion object {
        const val DEFAULT_WATER_GOAL_ML = 2000
        const val DEFAULT_GLASS_ML = 250

        /** The WHO's suggestion for adults: 150 minutes of moderate activity a week. */
        const val DEFAULT_EXERCISE_WEEKLY_MINUTES = 150
        val WATER_GOAL_CHOICES = listOf(1500, 2000, 2500, 3000)
        val GLASS_CHOICES = listOf(200, 250, 300, 500)
        val WATER_REMINDER_CHOICES: List<Int?> = listOf(null, 1, 2, 3)
        val EXERCISE_TARGET_CHOICES = listOf(75, 150, 225, 300)
        val BEDTIME_REMINDER_CHOICES: List<Int?> = listOf(null, 15, 30, 60)
    }
}

data class WaterDrink(val id: Long, val date: LocalDate, val amountMl: Int, val at: Instant)

enum class ExerciseKind { WALK, RUN, GYM, CYCLING, SWIM, SPORT, YOGA, OTHER }

data class ExerciseSession(
    val id: Long,
    val date: LocalDate,
    val kind: ExerciseKind,
    val minutes: Int,
    val note: String,
    val createdAt: Instant,
)

/** One night, filed under the morning the user woke up. */
data class SleepLog(val id: Long, val date: LocalDate, val bedtime: LocalTime, val wakeTime: LocalTime) {
    val minutes: Int get() = DayRhythm.minutesBetween(bedtime, wakeTime)
}

/** A medicine the user takes at fixed times each day. LifePilot only reminds; it gives no advice. */
data class Medication(
    val id: Long,
    val name: String,
    /** Free text, as written on the box or prescription, e.g. "1 tablet" or "5 ml". */
    val dose: String,
    /** Sorted, no duplicates. */
    val times: List<LocalTime>,
    val active: Boolean,
    val createdAt: Instant,
    val lastReminderAt: Instant?,
) {
    fun toDraft() = MedicationDraft(name, dose, times, active)
}

data class MedicationDose(val id: Long, val medicationId: Long, val date: LocalDate, val time: LocalTime, val takenAt: Instant)

data class MedicationDraft(
    val name: String = "",
    val dose: String = "",
    val times: List<LocalTime> = emptyList(),
    val active: Boolean = true,
) {
    fun normalized() = copy(name = name.trim(), dose = dose.trim(), times = times.map { it.withSecond(0).withNano(0) }.distinct().sorted())

    fun validate(): List<MedicationError> = buildList {
        if (name.isBlank()) add(MedicationError.NAME_BLANK)
        if (name.trim().length > LifestyleLimits.MAX_NAME) add(MedicationError.NAME_TOO_LONG)
        if (dose.trim().length > LifestyleLimits.MAX_DOSE) add(MedicationError.DOSE_TOO_LONG)
        if (times.isEmpty()) add(MedicationError.NO_TIMES)
        if (times.distinct().size > LifestyleLimits.MAX_TIMES) add(MedicationError.TOO_MANY_TIMES)
    }
}

enum class MedicationError { NAME_BLANK, NAME_TOO_LONG, DOSE_TOO_LONG, NO_TIMES, TOO_MANY_TIMES }

class InvalidMedicationException(val errors: List<MedicationError>) : IllegalArgumentException("Invalid medication: $errors")

object LifestyleLimits {
    const val MAX_NAME = 60
    const val MAX_DOSE = 60
    const val MAX_NOTE = 200
    const val MAX_TIMES = 8

    /** One drink: up to five litres. */
    const val MAX_DRINK_ML = 5000

    /** One session: up to ten hours. */
    const val MAX_EXERCISE_MINUTES = 600
}

/** Totals the lifestyle screen shows. Pure, so the numbers are easy to test. */
object LifestyleStats {
    fun waterOn(date: LocalDate, drinks: List<WaterDrink>): Int = drinks.filter { it.date == date }.sumOf { it.amountMl }

    /** The week containing [today], starting on [firstDay]. */
    fun weekOf(today: LocalDate, firstDay: DayOfWeek): ClosedRange<LocalDate> {
        val start = today.with(TemporalAdjusters.previousOrSame(firstDay))
        return start..start.plusDays(6)
    }

    fun exerciseMinutes(range: ClosedRange<LocalDate>, sessions: List<ExerciseSession>): Int =
        sessions.filter { it.date in range }.sumOf { it.minutes }

    /** Average sleep over the logs from [from] on; null without any. */
    fun averageSleepMinutes(from: LocalDate, logs: List<SleepLog>): Int? =
        logs.filter { !it.date.isBefore(from) }.takeIf { it.isNotEmpty() }?.map { it.minutes }?.average()?.toInt()
}
