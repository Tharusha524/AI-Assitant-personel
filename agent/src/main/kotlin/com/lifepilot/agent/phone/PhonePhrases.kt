package com.lifepilot.agent.phone

import com.lifepilot.agent.InputLanguage
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** What the assistant says after a phone command. */
internal class PhonePhrases private constructor(
    val opening: (String) -> String,
    val appNotFound: (String) -> String,
    /** Says "sent to the Clock app", because Android does not report back that the alarm is set. */
    val alarmSent: (String) -> String,
    val alarmWhen: String,
    val alarmTooFar: String,
    val timerSent: (String) -> String,
    val timerHowLong: String,
    val clockOpened: String,
    val lightOn: String,
    val lightOff: String,
    val volumeIs: (Int) -> String,
    val muted: String,
    val settingsOpened: String,
    val settingsToSwitch: String,
    val searching: (String) -> String,
    val refused: String,
    /** "Did you mean …?" for the few commands that can be guessed. */
    private val didYouMean: (String) -> String,
    private val guesses: List<String>,
    private val everyDay: String,
    private val every: (String) -> String,
    private val locale: Locale,
    private val units: List<String>,
) {
    fun askGuess(action: PhoneAction): String = didYouMean(
        when (action) {
            is PhoneAction.Flashlight -> if (action.on) guesses[0] else guesses[1]
            is PhoneAction.Volume -> if (action.change == VolumeChange.Up) guesses[2] else guesses[3]
            else -> error("Never guessed: $action")
        },
    )

    fun days(days: Set<DayOfWeek>): String =
        if (days.size == 7) everyDay else every(days.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) })

    /** "1 h 30 min", "45 s". */
    fun length(seconds: Int): String = listOf(seconds / 3600, seconds % 3600 / 60, seconds % 60)
        .zip(units).filter { it.first > 0 }.joinToString(" ") { "${it.first} ${it.second}" }

    companion object {
        fun of(language: InputLanguage) = when (language) {
            InputLanguage.ENGLISH -> english
            InputLanguage.SINHALA -> sinhala
            InputLanguage.SINGLISH -> singlish
        }

        private val english = PhonePhrases(
            opening = { "Opening $it." },
            appNotFound = { "I couldn't find an app called \"$it\" on this phone." },
            alarmSent = { "I sent an alarm for $it to your Clock app." },
            alarmWhen = "What time should the alarm be? For example: \"set an alarm for 6 AM\".",
            alarmTooFar = "An alarm can only be for the next 24 hours. For a later day, say \"remind me\" with the day and time.",
            timerSent = { "I sent a $it timer to your Clock app." },
            timerHowLong = "How long should the timer be? For example: \"set a timer for 10 minutes\".",
            clockOpened = "I can't change alarms or timers myself, so I opened your Clock app.",
            lightOn = "Flashlight on.",
            lightOff = "Flashlight off.",
            volumeIs = { "Volume is now $it%." },
            muted = "Sound is off.",
            settingsOpened = "I opened the settings.",
            settingsToSwitch = "Android only lets you switch that yourself. I opened the page for you.",
            searching = { "Searching Google for \"$it\" in your browser." },
            refused = "Your phone didn't let me do that.",
            didYouMean = { "Did you mean: $it?" }, guesses = listOf("turn on the flashlight", "turn off the flashlight", "volume up", "volume down"),
            everyDay = "every day", every = { "every $it" }, locale = Locale.ENGLISH, units = listOf("h", "min", "s"),
        )
        private val sinhala = PhonePhrases(
            opening = { "$it විවෘත කරනවා." },
            appNotFound = { "\"$it\" නමින් app එකක් මේ දුරකථනයේ හමු වුණේ නැහැ." },
            alarmSent = { "$it එලාම් එකක් Clock app එකට යැව්වා." },
            alarmWhen = "එලාම් එක කීයටද? උදා: \"උදේ 6ට එලාම් එකක් තියන්න\".",
            alarmTooFar = "එලාම් එකක් තියන්න පුළුවන් ඊළඟ පැය 24ට පමණයි. ඊට පසු දවසකට \"මතක් කරන්න\" කියා කියන්න.",
            timerSent = { "$it ටයිමර් එකක් Clock app එකට යැව්වා." },
            timerHowLong = "ටයිමර් එක කොච්චර වෙලාවකටද? උදා: \"විනාඩි 10ක ටයිමර් එකක් දාන්න\".",
            clockOpened = "එලාම් සහ ටයිමර් වෙනස් කරන්න මට බැහැ, ඒ නිසා Clock app එක විවෘත කළා.",
            lightOn = "ටෝච් එක දැම්මා.",
            lightOff = "ටෝච් එක නිව්වා.",
            volumeIs = { "ශබ්දය දැන් $it%." },
            muted = "ශබ්දය නිවා දැම්මා.",
            settingsOpened = "සැකසුම් විවෘත කළා.",
            settingsToSwitch = "එය වෙනස් කරන්න Android ඉඩ දෙන්නේ ඔබට පමණයි. මම පිටුව විවෘත කළා.",
            searching = { "\"$it\" ගැන ඔබේ browser එකේ Google සෙවුමක් විවෘත කළා." },
            refused = "දුරකථනය ඊට ඉඩ දුන්නේ නැහැ.",
            didYouMean = { "ඔබ කිව්වේ $it කියලාද?" }, guesses = listOf("ටෝච් එක දාන්න", "ටෝච් එක නිවන්න", "ශබ්දය වැඩි කරන්න", "ශබ්දය අඩු කරන්න"),
            everyDay = "සෑම දිනකම", every = { "සෑම $it" }, locale = Locale.forLanguageTag("si"), units = listOf("පැය", "විනාඩි", "තත්පර"),
        )
        private val singlish = PhonePhrases(
            opening = { "$it open karanawa." },
            appNotFound = { "\"$it\" kiyala app ekak me phone eke nehe." },
            alarmSent = { "$it alarm ekak Clock app ekata yewwa." },
            alarmWhen = "Alarm eka keeyatada? Udaharana: \"ude 6ta alarm ekak danna\".",
            alarmTooFar = "Alarm ekak danna puluwan ilanga paya 24ta witharai. Eta passe dawasakata \"mathak karanna\" kiyanna.",
            timerSent = { "$it timer ekak Clock app ekata yewwa." },
            timerHowLong = "Timer eka kochchara welawakatada? Udaharana: \"vinadi 10ka timer ekak danna\".",
            clockOpened = "Alarms, timers wenas karanna mata bae, e nisa Clock app eka open kala.",
            lightOn = "Torch eka on kala.",
            lightOff = "Torch eka off kala.",
            volumeIs = { "Volume eka dan $it%." },
            muted = "Sadde off kala.",
            settingsOpened = "Settings open kala.",
            settingsToSwitch = "Eka on off karanna Android denne oyata witharai. Mama page eka open kala.",
            searching = { "\"$it\" gana browser eke Google search ekak open kala." },
            refused = "Phone eka ekata ida dunne nehe.",
            didYouMean = { "Oya kiwwe \"$it\" kiyalada?" }, guesses = listOf("torch eka danna", "torch eka niwanna", "sadde wadi karanna", "sadde adu karanna"),
            everyDay = "hemadama", every = { "hema $it" }, locale = Locale.ENGLISH, units = listOf("h", "min", "s"),
        )
    }
}
