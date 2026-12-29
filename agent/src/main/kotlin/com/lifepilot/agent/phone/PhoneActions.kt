package com.lifepilot.agent.phone

import com.lifepilot.agent.ActionExecutor
import com.lifepilot.agent.ActionOutcome
import com.lifepilot.agent.Choice
import com.lifepilot.agent.ChosenAction
import com.lifepilot.agent.InputLanguage
import com.lifepilot.agent.PendingAction
import com.lifepilot.agent.Phrases
import com.lifepilot.agent.TextMatch
import com.lifepilot.agent.time.WhenParser
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.phone.PhoneApp
import com.lifepilot.domain.phone.PhoneControl
import java.time.LocalDateTime
import javax.inject.Inject

/** Runs [PhoneAction]s and says what really happened. */
class PhoneActions @Inject constructor(private val phone: PhoneControl, private val time: TimeSource) {

    suspend fun run(action: PhoneAction, language: InputLanguage): ActionOutcome {
        val say = PhonePhrases.of(language)
        return when (action) {
            is PhoneAction.OpenApp -> when (val match = AppFinder.find(action.name, phone.apps())) {
                TextMatch.Result.None -> ActionOutcome.NotDone(say.appNotFound(action.name))
                is TextMatch.Result.One -> open(match.item, language)
                is TextMatch.Result.Several -> {
                    val choices = match.items.map { Choice(it.label, ChosenAction.OpenApp(it, language)) }
                    ActionOutcome.NeedsChoice(Phrases.of(language).whichOne(choices.map { it.label }), choices)
                }
            }
            is PhoneAction.SetAlarm -> setAlarm(action, language)
            is PhoneAction.StartTimer -> when (val seconds = action.seconds) {
                null -> ActionOutcome.NotDone(say.timerHowLong)
                else -> result(phone.startTimer(seconds), say.timerSent(say.length(seconds)), say)
            }
            is PhoneAction.ShowClock -> result(phone.showClock(action.timers), say.clockOpened, say)
            is PhoneAction.Flashlight -> result(phone.setFlashlight(action.on), if (action.on) say.lightOn else say.lightOff, say)
            is PhoneAction.Volume -> volume(action.change, say)
            is PhoneAction.OpenSettings ->
                result(phone.openSettings(action.page), if (action.toSwitch) say.settingsToSwitch else say.settingsOpened, say)
            is PhoneAction.SearchWeb -> result(phone.searchWeb(action.query), say.searching(action.query), say)
        }
    }

    /** Asks first; nothing happens until the user says yes. */
    fun ask(guess: PhoneAction, language: InputLanguage): ActionOutcome =
        ActionOutcome.NeedsConfirmation(PhonePhrases.of(language).askGuess(guess), PendingAction.Phone(guess, language))

    fun open(app: PhoneApp, language: InputLanguage): ActionOutcome {
        val say = PhonePhrases.of(language)
        return result(phone.openApp(app), say.opening(app.label), say)
    }

    private fun setAlarm(action: PhoneAction.SetAlarm, language: InputLanguage): ActionOutcome {
        val say = PhonePhrases.of(language)
        val words = Phrases.of(language)
        val now = LocalDateTime.ofInstant(time.now(), time.zone())
        val parsed = WhenParser.parse(action.text, now)
        val at = parsed.time ?: return ActionOutcome.NotDone(say.alarmWhen)
        val date = parsed.date ?: now.toLocalDate()
        val whenText = if (action.days.isEmpty()) {
            val moment = LocalDateTime.of(date, at)
            if (moment <= now) return ActionOutcome.NotDone(words.timePassed(words.at(date, at, now.toLocalDate())))
            // The clock app rings at the next such time, so a later day would ring too early.
            if (moment > now.plusDays(1)) return ActionOutcome.NotDone(say.alarmTooFar)
            words.at(date, at, now.toLocalDate())
        } else {
            "${say.days(action.days)} ${words.time(at)}"
        }
        val label = LABEL.find(parsed.remainder)?.groupValues?.get(1)?.trim()?.take(80)?.replaceFirstChar { it.uppercaseChar() }
        val sent = say.alarmSent(whenText) + if (parsed.ambiguousAmPm) " " + words.guessedPm(words.time(at)) else ""
        return result(phone.setAlarm(at, action.days, label), sent, say)
    }

    private fun volume(change: VolumeChange, say: PhonePhrases): ActionOutcome {
        val current = phone.volume() ?: return ActionOutcome.NotDone(say.refused)
        val target = when (change) {
            VolumeChange.Up -> current + STEP
            VolumeChange.Down -> current - STEP
            VolumeChange.Mute -> 0
            VolumeChange.Unmute -> if (current == 0) UNMUTED else current
            is VolumeChange.To -> change.percent
        }.coerceIn(0, 100)
        val now = phone.setVolume(target) ?: return ActionOutcome.NotDone(say.refused)
        return result(true, if (now == 0) say.muted else say.volumeIs(now), say)
    }

    private fun result(ok: Boolean, message: String, say: PhonePhrases): ActionOutcome =
        if (ok) ActionOutcome.Done(message, ActionExecutor.LABEL_PHONE) else ActionOutcome.NotDone(say.refused)

    private companion object {
        const val STEP = 20
        const val UNMUTED = 40

        /** "… to take the medicine", "… called Gym": the alarm's name. */
        val LABEL = Regex("\\b(?:to|called|named)\\s+(\\p{L}.*)$", RegexOption.IGNORE_CASE)
    }
}
