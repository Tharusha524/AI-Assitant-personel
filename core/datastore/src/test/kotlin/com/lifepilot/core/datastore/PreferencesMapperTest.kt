package com.lifepilot.core.datastore

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.model.AccentColor
import com.lifepilot.domain.model.DayRhythm
import com.lifepilot.domain.model.HomeSection
import com.lifepilot.domain.model.SchedulingStrategy
import com.lifepilot.domain.model.ThemeMode
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class PreferencesMapperTest {

    @Test
    fun emptyStorageGivesDefaults() {
        assertEquals(UserPreferences(), emptyPreferences().toUserPreferences())
    }

    @Test
    fun everyFieldSurvivesARoundTrip() {
        val original = UserPreferences(
            onboardingCompleted = true,
            themeMode = ThemeMode.DARK,
            accent = AccentColor.CORAL,
            dynamicColor = true,
            timeFormat = TimeFormat.TWENTY_FOUR_HOUR,
            firstDayOfWeek = DayOfWeek.SUNDAY,
            dayRhythm = DayRhythm(
                wakeTime = LocalTime.of(5, 30),
                sleepTime = LocalTime.of(0, 45),
                workStart = LocalTime.of(8, 15),
                workEnd = LocalTime.of(16, 50),
            ),
            defaultReminderMinutes = 30,
            schedulingStrategy = SchedulingStrategy.DEADLINE,
            breaksEnabled = false,
            weeklyReport = false,
            hiddenHomeSections = setOf(HomeSection.UPCOMING, HomeSection.DAY_RHYTHM, HomeSection.GOALS),
            focusMinutes = 45,
            breakMinutes = 10,
            currencyCode = "LKR",
            lifestyle = LifestyleSettings(
                waterGoalMl = 2500,
                glassMl = 300,
                waterReminderHours = 2,
                exerciseWeeklyMinutes = 225,
                bedtimeReminderMinutes = 30,
            ),
        )
        val stored = mutablePreferencesOf()
        stored.writeUserPreferences(original)
        assertEquals(original, stored.toUserPreferences())
    }

    @Test
    fun noDefaultReminderIsKept() {
        val stored = mutablePreferencesOf()
        stored.writeUserPreferences(UserPreferences(defaultReminderMinutes = null))
        assertNull(stored.toUserPreferences().defaultReminderMinutes)
    }

    @Test
    fun lifestyleRemindersThatAreOffStayOff() {
        val stored = mutablePreferencesOf()
        stored.writeUserPreferences(UserPreferences(lifestyle = LifestyleSettings(waterReminderHours = null, bedtimeReminderMinutes = null)))
        val read = stored.toUserPreferences().lifestyle
        assertNull(read.waterReminderHours)
        assertNull(read.bedtimeReminderMinutes)
    }

    @Test
    fun unknownEnumNameFallsBackToDefault() {
        val stored = mutablePreferencesOf(
            PreferenceKeys.THEME_MODE to "NEON",
            PreferenceKeys.ACCENT to "",
        )
        val prefs = stored.toUserPreferences()
        assertEquals(ThemeMode.SYSTEM, prefs.themeMode)
        assertEquals(AccentColor.PILOT_BLUE, prefs.accent)
    }

    @Test
    fun outOfRangeTimeFallsBackToDefault() {
        val stored = mutablePreferencesOf(
            PreferenceKeys.WAKE_MINUTE to 5000,
            PreferenceKeys.SLEEP_MINUTE to -3,
        )
        val rhythm = stored.toUserPreferences().dayRhythm
        assertEquals(DayRhythm().wakeTime, rhythm.wakeTime)
        assertEquals(DayRhythm().sleepTime, rhythm.sleepTime)
    }
}
