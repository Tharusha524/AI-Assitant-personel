package com.lifepilot.core.designsystem.component

import android.text.format.DateFormat
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.lifepilot.core.designsystem.R
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Recurrence
import com.lifepilot.domain.model.RecurrenceFrequency
import com.lifepilot.domain.model.TaskStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

@Composable
fun Priority.label(): String = stringResource(
    when (this) {
        Priority.URGENT -> R.string.core_designsystem_priority_urgent
        Priority.HIGH -> R.string.core_designsystem_priority_high
        Priority.MEDIUM -> R.string.core_designsystem_priority_medium
        Priority.LOW -> R.string.core_designsystem_priority_low
    },
)

@Composable
fun Priority.color(): Color = when (this) {
    Priority.URGENT -> MaterialTheme.colorScheme.error
    Priority.HIGH -> MaterialTheme.colorScheme.tertiary
    Priority.MEDIUM -> MaterialTheme.colorScheme.primary
    Priority.LOW -> MaterialTheme.colorScheme.outline
}

@Composable
fun TaskStatus.label(): String = stringResource(
    when (this) {
        TaskStatus.NOT_STARTED -> R.string.core_designsystem_status_not_started
        TaskStatus.IN_PROGRESS -> R.string.core_designsystem_status_in_progress
        TaskStatus.COMPLETED -> R.string.core_designsystem_status_completed
        TaskStatus.CANCELLED -> R.string.core_designsystem_status_cancelled
    },
)

/** "Today", "Tomorrow", "Yesterday", a weekday in the coming week, else a short date. */
@Composable
fun dueDateLabel(date: LocalDate, today: LocalDate): String {
    val locale = currentLocale()
    val days = ChronoUnit.DAYS.between(today, date)
    return when (days) {
        0L -> stringResource(R.string.core_designsystem_today)
        1L -> stringResource(R.string.core_designsystem_tomorrow)
        -1L -> stringResource(R.string.core_designsystem_yesterday)
        in 2L..6L -> date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        else -> {
            // Let the locale decide the order ("2 Jan" vs "Jan 2").
            val skeleton = if (date.year == today.year) "dMMM" else "dMMMyyyy"
            date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))
        }
    }
}

@Composable
fun dueLabel(date: LocalDate, time: LocalTime?, today: LocalDate, is24Hour: Boolean): String {
    val day = dueDateLabel(date, today)
    return if (time == null) day else "$day, ${formatTime(time, is24Hour, currentLocale())}"
}

@Composable
fun fullDateLabel(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(currentLocale()))

@Composable
fun durationLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> stringResource(R.string.core_designsystem_minutes_short, m)
        m == 0 -> stringResource(R.string.core_designsystem_hours_short, h)
        else -> stringResource(R.string.core_designsystem_hours_minutes_short, h, m)
    }
}

/** Plain-language summary, e.g. "Every 2 weeks on Mon, Thu". */
@Composable
fun Recurrence.summary(): String {
    val locale = currentLocale()
    val base = when (frequency) {
        RecurrenceFrequency.DAILY -> pluralStringResource(R.plurals.core_designsystem_every_n_days, interval, interval)
        RecurrenceFrequency.WEEKLY -> pluralStringResource(R.plurals.core_designsystem_every_n_weeks, interval, interval)
        RecurrenceFrequency.MONTHLY -> pluralStringResource(R.plurals.core_designsystem_every_n_months, interval, interval)
        RecurrenceFrequency.YEARLY -> pluralStringResource(R.plurals.core_designsystem_every_n_years, interval, interval)
    }
    val monthDay = dayOfMonth
    return when {
        frequency == RecurrenceFrequency.WEEKLY && daysOfWeek.isNotEmpty() -> {
            val days = daysOfWeek.sortedBy(DayOfWeek::getValue).joinToString(", ") {
                it.getDisplayName(TextStyle.SHORT, locale)
            }
            stringResource(R.string.core_designsystem_repeat_on_days, base, days)
        }
        frequency == RecurrenceFrequency.MONTHLY && monthDay != null ->
            stringResource(R.string.core_designsystem_repeat_on_month_day, base, monthDay)
        else -> base
    }
}
