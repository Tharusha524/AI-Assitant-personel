package com.lifepilot.core.datastore

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.HomeSection
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import java.time.LocalTime

/** Key names are stored on the device: never rename one without a migration. */
internal object PreferenceKeys {
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT = stringPreferencesKey("accent")
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val TIME_FORMAT = stringPreferencesKey("time_format")
    val FIRST_DAY_OF_WEEK = stringPreferencesKey("first_day_of_week")
    val WAKE_MINUTE = intPreferencesKey("wake_minute_of_day")
    val SLEEP_MINUTE = intPreferencesKey("sleep_minute_of_day")
    val WORK_START_MINUTE = intPreferencesKey("work_start_minute_of_day")
    val WORK_END_MINUTE = intPreferencesKey("work_end_minute_of_day")
    val DEFAULT_REMINDER_MINUTES = intPreferencesKey("default_reminder_minutes")
    val SCHEDULING_STRATEGY = stringPreferencesKey("scheduling_strategy")
    val BREAKS_ENABLED = booleanPreferencesKey("breaks_enabled")
    val HIDDEN_HOME_SECTIONS = stringSetPreferencesKey("hidden_home_sections")
    val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
    val BREAK_MINUTES = intPreferencesKey("break_minutes")

    // Every key by type, for backup and restore. A new key must be added to one of these.
    val BOOLEANS = listOf(ONBOARDING_COMPLETED, DYNAMIC_COLOR, BREAKS_ENABLED)
    val INTS = listOf(
        WAKE_MINUTE, SLEEP_MINUTE, WORK_START_MINUTE, WORK_END_MINUTE, DEFAULT_REMINDER_MINUTES, FOCUS_MINUTES, BREAK_MINUTES,
    )
    val STRINGS = listOf(THEME_MODE, ACCENT, TIME_FORMAT, FIRST_DAY_OF_WEEK, SCHEDULING_STRATEGY)
    val STRING_SETS = listOf(HIDDEN_HOME_SECTIONS)
    val ALL: List<Preferences.Key<*>> = BOOLEANS + INTS + STRINGS + STRING_SETS
}

/** Stored in place of a null reminder ("no default reminder"). */
private const val NO_REMINDER = -1

/** Stored timer lengths outside 1..this are ignored (the default is used). */
private const val MAX_TIMER_MINUTES = 240

internal fun Preferences.toUserPreferences(): UserPreferences {
    val d = UserPreferences()
    val k = PreferenceKeys
    return UserPreferences(
        onboardingCompleted = this[k.ONBOARDING_COMPLETED] ?: d.onboardingCompleted,
        themeMode = enumOrDefault(this[k.THEME_MODE], d.themeMode),
        accent = enumOrDefault(this[k.ACCENT], d.accent),
        dynamicColor = this[k.DYNAMIC_COLOR] ?: d.dynamicColor,
        timeFormat = enumOrDefault(this[k.TIME_FORMAT], d.timeFormat),
        firstDayOfWeek = enumOrDefault(this[k.FIRST_DAY_OF_WEEK], d.firstDayOfWeek),
        dayRhythm = DayRhythm(
            wakeTime = timeOrDefault(this[k.WAKE_MINUTE], d.dayRhythm.wakeTime),
            sleepTime = timeOrDefault(this[k.SLEEP_MINUTE], d.dayRhythm.sleepTime),
            workStart = timeOrDefault(this[k.WORK_START_MINUTE], d.dayRhythm.workStart),
            workEnd = timeOrDefault(this[k.WORK_END_MINUTE], d.dayRhythm.workEnd),
        ),
        defaultReminderMinutes = when (val stored = this[k.DEFAULT_REMINDER_MINUTES]) {
            null -> d.defaultReminderMinutes
            NO_REMINDER -> null
            else -> stored.takeIf { it > 0 } ?: d.defaultReminderMinutes
        },
        schedulingStrategy = enumOrDefault(this[k.SCHEDULING_STRATEGY], d.schedulingStrategy),
        breaksEnabled = this[k.BREAKS_ENABLED] ?: d.breaksEnabled,
        hiddenHomeSections = this[k.HIDDEN_HOME_SECTIONS]
            ?.mapNotNull { stored -> HomeSection.entries.firstOrNull { it.name == stored } }
            ?.toSet()
            ?: d.hiddenHomeSections,
        focusMinutes = this[k.FOCUS_MINUTES]?.takeIf { it in 1..MAX_TIMER_MINUTES } ?: d.focusMinutes,
        breakMinutes = this[k.BREAK_MINUTES]?.takeIf { it in 1..MAX_TIMER_MINUTES } ?: d.breakMinutes,
    )
}

internal fun MutablePreferences.writeUserPreferences(p: UserPreferences) {
    val k = PreferenceKeys
    this[k.ONBOARDING_COMPLETED] = p.onboardingCompleted
    this[k.THEME_MODE] = p.themeMode.name
    this[k.ACCENT] = p.accent.name
    this[k.DYNAMIC_COLOR] = p.dynamicColor
    this[k.TIME_FORMAT] = p.timeFormat.name
    this[k.FIRST_DAY_OF_WEEK] = p.firstDayOfWeek.name
    this[k.WAKE_MINUTE] = p.dayRhythm.wakeTime.toMinuteOfDay()
    this[k.SLEEP_MINUTE] = p.dayRhythm.sleepTime.toMinuteOfDay()
    this[k.WORK_START_MINUTE] = p.dayRhythm.workStart.toMinuteOfDay()
    this[k.WORK_END_MINUTE] = p.dayRhythm.workEnd.toMinuteOfDay()
    this[k.DEFAULT_REMINDER_MINUTES] = p.defaultReminderMinutes ?: NO_REMINDER
    this[k.SCHEDULING_STRATEGY] = p.schedulingStrategy.name
    this[k.BREAKS_ENABLED] = p.breaksEnabled
    this[k.HIDDEN_HOME_SECTIONS] = p.hiddenHomeSections.map { it.name }.toSet()
    this[k.FOCUS_MINUTES] = p.focusMinutes
    this[k.BREAK_MINUTES] = p.breakMinutes
}

private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
    name?.let { stored -> enumValues<E>().firstOrNull { it.name == stored } } ?: default

private fun timeOrDefault(minute: Int?, default: LocalTime): LocalTime =
    if (minute != null && minute in 0 until 24 * 60) minuteOfDayToLocalTime(minute) else default
