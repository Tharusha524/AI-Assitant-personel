package com.lifepilot.domain.voice

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

/** User choices for RoboFace. Speaking reminders is off until the user turns it on. */
data class RoboFaceSettings(
    val name: String = DEFAULT_NAME,
    /** Say each reminder aloud when its notification appears. */
    val speakReminders: Boolean = false,
    /** Tapping a task reminder opens RoboFace instead of the task. */
    val openFromReminders: Boolean = false,
    val quietHours: Boolean = true,
    val quietFrom: LocalTime = LocalTime.of(22, 0),
    val quietUntil: LocalTime = LocalTime.of(7, 0),
    val morningCheckIn: Boolean = false,
    val morningAt: LocalTime = LocalTime.of(7, 30),
    val eveningCheckIn: Boolean = false,
    val eveningAt: LocalTime = LocalTime.of(20, 30),
    /** The small floating face over other apps. Also needs Android's "display over other apps". */
    val bubble: Boolean = false,
    val bubblePlace: BubblePlace = BubblePlace(),
) {
    /** Whether [time] is in the quiet hours, which may run past midnight. Equal times mean all day. */
    fun isQuiet(time: LocalTime): Boolean = quietHours && when {
        quietFrom < quietUntil -> time >= quietFrom && time < quietUntil
        else -> time >= quietFrom || time < quietUntil
    }

    /** When this check-in comes each day; null when it is turned off. */
    fun checkInTime(kind: CheckInKind): LocalTime? = when (kind) {
        CheckInKind.MORNING -> morningAt.takeIf { morningCheckIn }
        CheckInKind.EVENING -> eveningAt.takeIf { eveningCheckIn }
    }

    companion object {
        const val DEFAULT_NAME = "RoboFace"
        const val MAX_NAME = 20

        /** One line, not too long; an empty name goes back to the default. */
        fun cleanName(name: String): String =
            name.replace(Regex("\\s+"), " ").trim().take(MAX_NAME).trim().ifEmpty { DEFAULT_NAME }
    }
}

interface RoboFaceSettingsRepository {
    val settings: Flow<RoboFaceSettings>

    suspend fun setName(name: String)
    suspend fun setSpeakReminders(enabled: Boolean)
    suspend fun setOpenFromReminders(enabled: Boolean)
    suspend fun setQuietHours(enabled: Boolean)
    suspend fun setQuietTimes(from: LocalTime, until: LocalTime)
    suspend fun setCheckIn(kind: CheckInKind, enabled: Boolean)
    suspend fun setCheckInTime(kind: CheckInKind, at: LocalTime)
    suspend fun setBubble(enabled: Boolean)
    suspend fun setBubblePlace(place: BubblePlace)
}

/** What the phone is doing at this moment, as far as speaking aloud is concerned. */
data class PhoneQuiet(
    /** Silent or vibrate. */
    val silent: Boolean = false,
    val doNotDisturb: Boolean = false,
    val inCall: Boolean = false,
    /** LifePilot is already speaking or listening. */
    val voiceBusy: Boolean = false,
)

/** A reminder that can be said aloud. */
sealed interface SpokenReminder {
    data class Task(val title: String) : SpokenReminder
    data class Habit(val title: String) : SpokenReminder
    data object Medicine : SpokenReminder
    data object Water : SpokenReminder
    data class Bedtime(val minutes: Int) : SpokenReminder
    data class CheckIn(val message: CheckInMessage) : SpokenReminder
}

/** The rules for saying reminders aloud: when it is allowed, and the words. */
object ReminderSpeech {
    private const val MAX_TITLE = 120

    fun allowed(settings: RoboFaceSettings, time: LocalTime, phone: PhoneQuiet): Boolean =
        settings.speakReminders && !settings.isQuiet(time) &&
            !phone.silent && !phone.doNotDisturb && !phone.inCall && !phone.voiceBusy

    /**
     * What to say. People nearby can hear it, so a medicine's name is never said, and with the
     * app lock on ([hideDetails]) no titles are.
     */
    fun text(reminder: SpokenReminder, hideDetails: Boolean): String = when (reminder) {
        is SpokenReminder.Task -> if (hideDetails) "You have a reminder." else "Reminder: ${title(reminder.title)}"
        is SpokenReminder.Habit -> if (hideDetails) "Time for a habit." else "Time for your habit: ${title(reminder.title)}"
        SpokenReminder.Medicine -> "Time to take your medicine."
        SpokenReminder.Water -> "Time for some water."
        is SpokenReminder.Bedtime ->
            if (reminder.minutes == 1) "Bedtime is in one minute." else "Bedtime is in ${reminder.minutes} minutes."
        is SpokenReminder.CheckIn -> SpeechText.forSpeech(if (hideDetails) reminder.message.withoutNames else reminder.message.text)
    }

    private fun title(raw: String): String {
        val text = SpeechText.forSpeech(raw)
        if (text.length <= MAX_TITLE) return text
        return text.take(MAX_TITLE).substringBeforeLast(' ').trimEnd('.', ',', ' ') + "."
    }
}
