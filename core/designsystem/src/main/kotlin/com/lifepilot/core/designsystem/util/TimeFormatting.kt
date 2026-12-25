package com.lifepilot.core.designsystem.util

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.ConfigurationCompat
import com.lifepilot.domain.model.TimeFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Whether times should show as 24-hour, following the user's choice or the phone's setting. */
@Composable
fun TimeFormat.is24Hour(): Boolean = when (this) {
    TimeFormat.SYSTEM -> DateFormat.is24HourFormat(LocalContext.current)
    TimeFormat.TWELVE_HOUR -> false
    TimeFormat.TWENTY_FOUR_HOUR -> true
}

@Composable
fun currentLocale(): Locale =
    ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

fun formatTime(time: LocalTime, is24Hour: Boolean, locale: Locale): String =
    time.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale))

fun formatLongDate(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
