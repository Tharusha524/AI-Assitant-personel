package com.lifepilot.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.lifepilot.domain.voice.BubblePlace
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.RoboFaceSettings
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** RoboFace's settings, kept in the same file as the voice settings. */
@Singleton
class RoboFaceSettingsDataSource @Inject constructor(
    @param:VoiceStore private val dataStore: DataStore<Preferences>,
) : RoboFaceSettingsRepository {

    override val settings: Flow<RoboFaceSettings> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            val default = RoboFaceSettings()
            RoboFaceSettings(
                name = RoboFaceSettings.cleanName(prefs[NAME].orEmpty()),
                speakReminders = prefs[SPEAK_REMINDERS] ?: default.speakReminders,
                openFromReminders = prefs[OPEN_FROM_REMINDERS] ?: default.openFromReminders,
                quietHours = prefs[QUIET] ?: default.quietHours,
                quietFrom = prefs[QUIET_FROM].toTime() ?: default.quietFrom,
                quietUntil = prefs[QUIET_UNTIL].toTime() ?: default.quietUntil,
                morningCheckIn = prefs[MORNING] ?: default.morningCheckIn,
                morningAt = prefs[MORNING_AT].toTime() ?: default.morningAt,
                eveningCheckIn = prefs[EVENING] ?: default.eveningCheckIn,
                eveningAt = prefs[EVENING_AT].toTime() ?: default.eveningAt,
                bubble = prefs[BUBBLE] ?: default.bubble,
                bubblePlace = BubblePlace(
                    rightSide = prefs[BUBBLE_RIGHT] ?: default.bubblePlace.rightSide,
                    height = prefs[BUBBLE_HEIGHT] ?: default.bubblePlace.height,
                ),
            )
        }
        .distinctUntilChanged()

    override suspend fun setName(name: String) {
        dataStore.edit { it[NAME] = RoboFaceSettings.cleanName(name) }
    }

    override suspend fun setSpeakReminders(enabled: Boolean) {
        dataStore.edit { it[SPEAK_REMINDERS] = enabled }
    }

    override suspend fun setOpenFromReminders(enabled: Boolean) {
        dataStore.edit { it[OPEN_FROM_REMINDERS] = enabled }
    }

    override suspend fun setQuietHours(enabled: Boolean) {
        dataStore.edit { it[QUIET] = enabled }
    }

    override suspend fun setQuietTimes(from: LocalTime, until: LocalTime) {
        dataStore.edit {
            it[QUIET_FROM] = from.toMinute()
            it[QUIET_UNTIL] = until.toMinute()
        }
    }

    override suspend fun setCheckIn(kind: CheckInKind, enabled: Boolean) {
        dataStore.edit { it[if (kind == CheckInKind.MORNING) MORNING else EVENING] = enabled }
    }

    override suspend fun setCheckInTime(kind: CheckInKind, at: LocalTime) {
        dataStore.edit { it[if (kind == CheckInKind.MORNING) MORNING_AT else EVENING_AT] = at.toMinute() }
    }

    override suspend fun setBubble(enabled: Boolean) {
        dataStore.edit { it[BUBBLE] = enabled }
    }

    override suspend fun setBubblePlace(place: BubblePlace) {
        dataStore.edit {
            it[BUBBLE_RIGHT] = place.rightSide
            it[BUBBLE_HEIGHT] = place.height
        }
    }

    private fun LocalTime.toMinute() = hour * 60 + minute

    private fun Int?.toTime(): LocalTime? = this?.takeIf { it in 0 until 24 * 60 }?.let { LocalTime.of(it / 60, it % 60) }

    private companion object {
        val NAME = stringPreferencesKey("roboface_name")
        val SPEAK_REMINDERS = booleanPreferencesKey("roboface_speak_reminders")
        val OPEN_FROM_REMINDERS = booleanPreferencesKey("roboface_open_from_reminders")
        val QUIET = booleanPreferencesKey("roboface_quiet_hours")
        val QUIET_FROM = intPreferencesKey("roboface_quiet_from_minute")
        val QUIET_UNTIL = intPreferencesKey("roboface_quiet_until_minute")
        val MORNING = booleanPreferencesKey("roboface_morning_check_in")
        val MORNING_AT = intPreferencesKey("roboface_morning_minute")
        val EVENING = booleanPreferencesKey("roboface_evening_check_in")
        val EVENING_AT = intPreferencesKey("roboface_evening_minute")
        val BUBBLE = booleanPreferencesKey("roboface_bubble")
        val BUBBLE_RIGHT = booleanPreferencesKey("roboface_bubble_right")
        val BUBBLE_HEIGHT = floatPreferencesKey("roboface_bubble_height")
    }
}
