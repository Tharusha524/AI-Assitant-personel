package com.lifepilot.domain.model

import com.lifepilot.domain.lifestyle.LifestyleSettings
import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AccentColor { PILOT_BLUE, TEAL, VIOLET, CORAL, FOREST }

enum class TimeFormat { SYSTEM, TWELVE_HOUR, TWENTY_FOUR_HOUR }

enum class SchedulingStrategy { PRIORITY, DEADLINE, BALANCED }

/** Sections of the Home screen the user can hide. */
enum class HomeSection { PROGRESS, TODAY, UPCOMING, HABITS, GOALS, DAY_RHYTHM }

/**
 * Everything the user chose during onboarding or in settings. Stored only on the device.
 * Defaults are used for anything the user skipped.
 */
data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentColor = AccentColor.PILOT_BLUE,
    val dynamicColor: Boolean = false,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM,
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val dayRhythm: DayRhythm = DayRhythm(),
    /** Minutes before a task is due to remind the user; null means no default reminder. */
    val defaultReminderMinutes: Int? = DEFAULT_REMINDER_MINUTES,
    val schedulingStrategy: SchedulingStrategy = SchedulingStrategy.BALANCED,
    val breaksEnabled: Boolean = true,
    val hiddenHomeSections: Set<HomeSection> = emptySet(),
    val focusMinutes: Int = DEFAULT_FOCUS_MINUTES,
    val breakMinutes: Int = DEFAULT_BREAK_MINUTES,
    /** ISO 4217 code for money amounts; null until the user picks one. */
    val currencyCode: String? = null,
    val lifestyle: LifestyleSettings = LifestyleSettings(),
    /** A short summary of the week as a notification on its last evening. */
    val weeklyReport: Boolean = true,
) {
    companion object {
        const val DEFAULT_REMINDER_MINUTES = 10
        const val DEFAULT_FOCUS_MINUTES = 25
        const val DEFAULT_BREAK_MINUTES = 5
        val FOCUS_CHOICES = listOf(15, 25, 45, 60, 90)
        val BREAK_CHOICES = listOf(5, 10, 15, 20)
        val REMINDER_CHOICES: List<Int?> = listOf(null, 5, 10, 15, 30, 60)
    }
}
