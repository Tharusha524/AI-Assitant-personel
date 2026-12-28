package com.lifepilot.agent.presence

import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.VoiceInput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/** What the assistant is doing, for anything that shows it (RoboFace, later a floating bubble). */
enum class Presence { IDLE, LISTENING, THINKING, SPEAKING, HAPPY, SORRY }

/** [level] is the microphone level (0..1) while listening, else 0. */
data class PresenceSnapshot(val presence: Presence, val level: Float = 0f)

/** The assistant's own part: working on an answer, and how the last one went. */
@Singleton
class AssistantMood @Inject constructor() {
    private val _thinking = MutableStateFlow(0)
    private val _moment = MutableStateFlow<Moment?>(null)

    /** More than one answer can be in progress (chat and RoboFace); thinking while any is. */
    val thinking: Flow<Boolean> = _thinking.map { it > 0 }
    internal val moment: StateFlow<Moment?> = _moment.asStateFlow()

    internal data class Moment(val presence: Presence, val serial: Long)

    private var serial = 0L

    fun started() {
        _thinking.value++
    }

    /** [didSomething]: an action ran (task added, note saved…); [failed]: the answer is "sorry". */
    fun finished(didSomething: Boolean = false, failed: Boolean = false) {
        _thinking.value = (_thinking.value - 1).coerceAtLeast(0)
        react(didSomething, failed)
    }

    /** A short happy or sorry face, for results that needed no thinking (a tapped "Yes"). */
    fun react(didSomething: Boolean = false, failed: Boolean = false) {
        when {
            failed -> _moment.value = Moment(Presence.SORRY, ++serial)
            didSomething -> _moment.value = Moment(Presence.HAPPY, ++serial)
        }
    }
}

/**
 * One state from all parts: the microphone wins, then the voice, then thinking, then a short
 * happy or sorry moment after an answer. Nothing here runs the AI; it only watches.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PresenceFeed @Inject constructor(
    private val mood: AssistantMood,
    private val speaker: Speaker,
    private val voiceInput: VoiceInput,
) {
    private val moments: Flow<Presence?> = mood.moment.flatMapLatest { m ->
        if (m == null) flowOf(null) else flow {
            emit(m.presence)
            delay(MOMENT_MS)
            emit(null)
        }
    }

    val state: Flow<PresenceSnapshot> = combine(voiceInput.state, speaker.state, mood.thinking, moments) { listen, speaking, thinking, moment ->
        when {
            listen is ListenState.Listening -> PresenceSnapshot(Presence.LISTENING, listen.level)
            listen is ListenState.Transcribing -> PresenceSnapshot(Presence.THINKING)
            speaking is SpeakerState.Speaking -> PresenceSnapshot(Presence.SPEAKING)
            thinking -> PresenceSnapshot(Presence.THINKING)
            moment != null -> PresenceSnapshot(moment)
            else -> PresenceSnapshot(Presence.IDLE)
        }
    }.distinctUntilChanged()

    private companion object {
        const val MOMENT_MS = 1_800L
    }
}
