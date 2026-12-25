package com.lifepilot.domain.model

import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AccentColor { PILOT_BLUE, TEAL, VIOLET, CORAL, FOREST }

enum class TimeFormat { SYSTEM, TWELVE_HOUR, TWENTY_FOUR_HOUR }

enum class SchedulingStrategy { PRIORITY, DEADLINE, BALANCED }

/** Sections of the Home screen the user can hide. */
enum class HomeSection { PROGRESS, TODAY, UPCOMING, DAY_RHYTHM }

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
) {
    companion object {
        const val DEFAULT_REMINDER_MINUTES = 10
        val REMINDER_CHOICES: List<Int?> = listOf(null, 5, 10, 15, 30, 60)
    }
}
