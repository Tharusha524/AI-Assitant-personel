package com.lifepilot.domain.lifestyle

import com.lifepilot.domain.model.DayRhythm
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** When the next lifestyle reminders are due. Pure functions of the time and the user's data. */
object LifestyleSchedule {

    /**
     * Every [everyHours] after waking, while still awake. A day's reminders stop once its water
     * goal is reached ([goalReached] is asked with the date the user woke up that day).
     */
    fun nextWaterReminder(now: ZonedDateTime, rhythm: DayRhythm, everyHours: Int, goalReached: (LocalDate) -> Boolean): Instant? {
        if (everyHours <= 0 || rhythm.awakeMinutes == 0) return null
        val step = everyHours * 60
        // Yesterday too: when bedtime is after midnight, yesterday's waking day is still going.
        for (offset in -1L..1L) {
            val day = now.toLocalDate().plusDays(offset)
            if (goalReached(day)) continue
            val wake = day.atTime(rhythm.wakeTime).atZone(now.zone)
            var minutes = step
            while (minutes < rhythm.awakeMinutes) {
                val at = wake.plusMinutes(minutes.toLong())
                if (at.isAfter(now)) return at.toInstant()
                minutes += step
            }
        }
        return null
    }

    /** [minutesBefore] the usual bedtime, every day. */
    fun nextBedtimeReminder(now: ZonedDateTime, sleepTime: LocalTime, minutesBefore: Int): Instant {
        val time = sleepTime.minusMinutes(minutesBefore.toLong())
        // A bedtime just after midnight puts the reminder on the evening before.
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return (if (today.isAfter(now)) today else today.plusDays(1)).toInstant()
    }

    /** The next dose of [medication] that is not taken yet, today or tomorrow; null when stopped. */
    fun nextDose(now: ZonedDateTime, medication: Medication, taken: (LocalDate, LocalTime) -> Boolean): Dose? {
        if (!medication.active || medication.times.isEmpty()) return null
        for (offset in 0L..1L) {
            val day = now.toLocalDate().plusDays(offset)
            for (time in medication.times) {
                val at = day.atTime(time).atZone(now.zone)
                if (at.isAfter(now) && !taken(day, time)) return Dose(day, time, at.toInstant())
            }
        }
        return null
    }

    /** The last dose due at or before [now] since [since], if it was not taken. For missed alarms. */
    fun missedDose(since: ZonedDateTime, now: ZonedDateTime, medication: Medication, taken: (LocalDate, LocalTime) -> Boolean): Dose? {
        if (!medication.active) return null
        var day = since.toLocalDate()
        var found: Dose? = null
        while (!day.isAfter(now.toLocalDate())) {
            for (time in medication.times) {
                val at = day.atTime(time).atZone(now.zone)
                if (at.isAfter(since) && !at.isAfter(now) && !taken(day, time)) found = Dose(day, time, at.toInstant())
            }
            day = day.plusDays(1)
        }
        return found
    }

    data class Dose(val date: LocalDate, val time: LocalTime, val at: Instant)
}
