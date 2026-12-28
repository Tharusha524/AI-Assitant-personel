package com.lifepilot.core.notifications

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.PhoneQuiet
import com.lifepilot.domain.voice.ReminderSpeech
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import com.lifepilot.domain.voice.SpeakResult
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.SpeechText
import com.lifepilot.domain.voice.SpokenReminder
import com.lifepilot.domain.voice.VoiceInput
import com.lifepilot.domain.voice.VoiceSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Says a reminder aloud just after its notification appears, if the user turned this on and
 * nothing asks for quiet ([ReminderSpeech] has the rules). The notification is always shown;
 * the voice is an extra. Two reminders at the same time are said one after the other.
 */
@Singleton
class ReminderVoice @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: RoboFaceSettingsRepository,
    private val voiceSettings: VoiceSettingsRepository,
    private val appLock: AppLockRepository,
    private val speaker: Speaker,
    private val voiceInput: VoiceInput,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val turn = Mutex()

    /**
     * Null when it stayed quiet. [asked]: the user opened this reminder in RoboFace, so it is
     * said even with "speak reminders" off; the other rules still count.
     */
    suspend fun say(reminder: SpokenReminder, asked: Boolean = false): SpeakResult? = withTimeoutOrNull(MAX_MS) {
        if (!asked && !settings.settings.first().speakReminders) return@withTimeoutOrNull null
        turn.withLock {
            // Let the notification's own sound finish first.
            if (!asked) {
                // The phone's voice can take seconds to start, so that is done meanwhile.
                coroutineScope {
                    launch { speaker.supports(SpeechLanguage.ENGLISH) }
                    delay(AFTER_SOUND_MS)
                }
            }
            val now = settings.settings.first().let { if (asked) it.copy(speakReminders = true) else it }
            if (!ReminderSpeech.allowed(now, time.zonedNow().toLocalTime(), phoneQuiet())) return@withLock null
            val text = ReminderSpeech.text(reminder, hideDetails = appLock.settings.first().enabled)
            speaker.speak(text, KEY, SpeechText.languageOf(text), voiceSettings.settings.first().speechRate)
        }
    }

    /**
     * [say] for an alarm. Android gives a receiver about ten seconds, but a voice that starts
     * slowly or a long title may need more, so the speaking goes on after the receiver ends.
     */
    suspend fun sayFromReceiver(reminder: SpokenReminder) {
        val speaking = scope.launch { say(reminder) }
        withTimeoutOrNull(RECEIVER_MS) { speaking.join() }
    }

    private fun phoneQuiet(): PhoneQuiet {
        val audio = context.getSystemService(AudioManager::class.java)
        val filter = context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
        return PhoneQuiet(
            silent = audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL,
            doNotDisturb = filter != NotificationManager.INTERRUPTION_FILTER_ALL && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
            inCall = audio?.mode != AudioManager.MODE_NORMAL,
            voiceBusy = speaker.state.value != SpeakerState.Idle ||
                voiceInput.state.value is ListenState.Listening || voiceInput.state.value is ListenState.Transcribing,
        )
    }

    private companion object {
        /** Not a saved message, so no screen shows a Stop button on one. */
        const val KEY = -10L
        const val AFTER_SOUND_MS = 1_200L

        /** After this a reminder is old news; it stays on screen as a notification. */
        const val MAX_MS = 45_000L
        const val RECEIVER_MS = 8_000L
    }
}
