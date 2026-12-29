package com.lifepilot.domain.phone

import java.time.DayOfWeek
import java.time.LocalTime

/** An app the user can open. [id] is only for [PhoneControl.openApp]. */
data class PhoneApp(val id: String, val label: String)

enum class SettingsPage { MAIN, WIFI, BLUETOOTH, MOBILE_DATA, HOTSPOT, AIRPLANE, LOCATION, SOUND, DISPLAY, BATTERY, STORAGE, DATE_TIME }

/**
 * The few things the assistant may do to the phone outside LifePilot. This fixed list is all
 * there is: nothing here can read the screen, tap in other apps, call or send messages. Each
 * function returns false (or null) when the phone refused, so success is never made up.
 */
interface PhoneControl {
    suspend fun apps(): List<PhoneApp>
    fun openApp(app: PhoneApp): Boolean

    /** Hands an alarm to the phone's own clock app. With no [days] it rings once, at the next [time]. */
    fun setAlarm(time: LocalTime, days: Set<DayOfWeek>, label: String?): Boolean
    fun startTimer(seconds: Int): Boolean

    /** Opens the clock app's list, for changes only the user can make. */
    fun showClock(timers: Boolean): Boolean
    fun setFlashlight(on: Boolean): Boolean

    /** Media volume, 0..100. */
    fun volume(): Int?

    /** Returns the volume the phone really has afterwards. */
    fun setVolume(percent: Int): Int?
    fun openSettings(page: SettingsPage): Boolean

    /** Opens a Google search in the user's browser. LifePilot itself sends nothing and does not see the results. */
    fun searchWeb(query: String): Boolean
}
