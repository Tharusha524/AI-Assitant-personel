package com.lifepilot.agent.phone

import com.lifepilot.domain.phone.SettingsPage
import java.time.DayOfWeek

/** A command for the phone itself, recognised by [PhoneCommands] and run by [PhoneActions]. */
sealed interface PhoneAction {
    data class OpenApp(val name: String) : PhoneAction

    /** [text] holds the time in the user's words; [days] is empty for an alarm that rings once. */
    data class SetAlarm(val text: String, val days: Set<DayOfWeek>) : PhoneAction

    /** [seconds] is null when the user did not say how long. */
    data class StartTimer(val seconds: Int?) : PhoneAction
    data class ShowClock(val timers: Boolean) : PhoneAction
    data class Flashlight(val on: Boolean) : PhoneAction
    data class Volume(val change: VolumeChange) : PhoneAction

    /** [toSwitch]: the user asked to turn it on or off, which Android leaves to the user. */
    data class OpenSettings(val page: SettingsPage, val toSwitch: Boolean) : PhoneAction

    /** A Google search in the browser. */
    data class SearchWeb(val query: String) : PhoneAction
}

sealed interface VolumeChange {
    data object Up : VolumeChange
    data object Down : VolumeChange
    data object Mute : VolumeChange
    data object Unmute : VolumeChange
    data class To(val percent: Int) : VolumeChange
}
