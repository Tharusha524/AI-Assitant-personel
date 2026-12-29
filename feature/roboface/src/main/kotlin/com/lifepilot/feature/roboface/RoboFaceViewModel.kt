package com.lifepilot.feature.roboface

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.agent.Assistant
import com.lifepilot.agent.AssistantEvent
import com.lifepilot.agent.Choice
import com.lifepilot.agent.PendingAction
import com.lifepilot.agent.SpokenAnswer
import com.lifepilot.agent.Turn
import com.lifepilot.agent.presence.AssistantMood
import com.lifepilot.agent.presence.Presence
import com.lifepilot.agent.presence.PresenceFeed
import com.lifepilot.agent.presence.PresenceSnapshot
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.notifications.CheckInReader
import com.lifepilot.core.notifications.ReminderVoice
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.ConversationRepository
import com.lifepilot.domain.model.SnoozeOption
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.ListenResult
import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.RoboFaceSettings
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.SpeechText
import com.lifepilot.domain.voice.SpokenReminder
import com.lifepilot.domain.voice.VoiceInput
import com.lifepilot.domain.voice.VoiceSettingsRepository
import com.lifepilot.feature.roboface.navigation.RoboFaceRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** What RoboFace shows: what it is doing, the last words said and the reply. */
data class RoboFaceUiState(
    val presence: PresenceSnapshot = PresenceSnapshot(Presence.IDLE),
    val heard: String? = null,
    val reply: String? = null,
    val pending: PendingAction? = null,
    val choices: List<Choice> = emptyList(),
    val problem: ListenResult? = null,
    /** The check-in being shown, until the user starts talking. */
    val checkIn: CheckInKind? = null,
    /** What the user calls it. */
    val name: String = RoboFaceSettings.DEFAULT_NAME,
    /** The task whose reminder was tapped, until it is done or snoozed. */
    val reminder: Task? = null,
    /** Where a looked-up answer came from. */
    val source: String? = null,
)

private data class Talk(
    val heard: String? = null,
    val reply: String? = null,
    val pending: PendingAction? = null,
    val choices: List<Choice> = emptyList(),
    val problem: ListenResult? = null,
    val checkIn: CheckInKind? = null,
    /** "From Wikipedia: Kidney" under an answer that was looked up. */
    val source: String? = null,
)

/**
 * Face-to-face talk: listen, answer with the same assistant as the chat, speak the answer.
 * The talk is saved as a normal conversation, so it is in the chat history too.
 */
@HiltViewModel
class RoboFaceViewModel @Inject constructor(
    private val assistant: Assistant,
    private val conversations: ConversationRepository,
    private val speaker: Speaker,
    private val voiceInput: VoiceInput,
    private val voiceSettings: VoiceSettingsRepository,
    private val tasks: TaskRepository,
    private val preferences: UserPreferencesRepository,
    private val reminderVoice: ReminderVoice,
    private val mood: AssistantMood,
    private val checkIns: CheckInReader,
    private val time: TimeSource,
    roboFaceSettings: RoboFaceSettingsRepository,
    presenceFeed: PresenceFeed,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = savedState.toRoute<RoboFaceRoute>()
    private val reminderTaskId = MutableStateFlow(route.taskId)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val reminder: Flow<Task?> = reminderTaskId.flatMapLatest { id ->
        if (id == null) flowOf(null) else tasks.observeTask(id).map { task -> task?.takeIf { it.isOpen } }
    }
    private val talk = MutableStateFlow(Talk())
    private var conversationId: Long? = null
    private var job: Job? = null

    val state: StateFlow<RoboFaceUiState> = combine(presenceFeed.state, talk, roboFaceSettings.settings, reminder) { presence, t, settings, task ->
        RoboFaceUiState(presence, t.heard, t.reply, t.pending, t.choices, t.problem, t.checkIn, settings.name, task, t.source)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoboFaceUiState())

    init {
        // The voice takes a moment to start; ready now means the first answer is not late.
        viewModelScope.launch { speaker.supports(SpeechLanguage.ENGLISH) }
        // Opened by tapping a reminder or check-in: say it, once (not again after the screen is rebuilt).
        val alreadySaid = savedState.get<Boolean>(SAID) == true
        savedState[SAID] = true
        viewModelScope.launch {
            if (route.taskId != null && !alreadySaid) {
                reminder.first()?.let { reminderVoice.say(SpokenReminder.Task(it.title), asked = true) }
            }
            route.checkIn?.let { kind ->
                // Read now, so it is right even if the notification was tapped hours later.
                val message = checkIns.read(kind)
                talk.update { it.copy(reply = message.text, checkIn = kind) }
                if (!alreadySaid) reminderVoice.say(SpokenReminder.CheckIn(message), asked = true)
            }
        }
    }

    /** The day the check-in's button plans: today in the morning, tomorrow in the evening. */
    fun dayToPlan(kind: CheckInKind): LocalDate = if (kind == CheckInKind.MORNING) time.today() else time.today().plusDays(1)

    fun completeReminder() = withReminder { id ->
        tasks.complete(id)
        mood.react(didSomething = true)
    }

    fun snoozeReminder() = withReminder { id ->
        tasks.snooze(id, SnoozeOption.TEN_MINUTES.until(time.now(), time.zone(), preferences.preferences.first().dayRhythm))
    }

    /** The buttons go away at once, so a second tap does nothing. */
    private fun withReminder(action: suspend (Long) -> Unit) {
        val id = reminderTaskId.value ?: return
        reminderTaskId.value = null
        viewModelScope.launch { action(id) }
    }

    fun clearProblem() {
        talk.update { it.copy(problem = null) }
    }

    /**
     * The one big button: listen; while listening, stop and answer; while speaking, be quiet;
     * while thinking, stop the answer. (The screen has checked the microphone permission.)
     */
    fun talk() {
        when {
            voiceInput.state.value is ListenState.Listening -> voiceInput.finish()
            voiceInput.state.value is ListenState.Transcribing -> Unit
            job?.isActive == true -> assistant.stop()
            speaker.state.value is SpeakerState.Speaking -> speaker.stop()
            else -> job = viewModelScope.launch { listenAndAnswer() }
        }
    }

    fun cancelListening() = voiceInput.cancel()

    fun showProblem(problem: ListenResult) {
        talk.update { it.copy(problem = problem) }
    }

    private suspend fun listenAndAnswer() {
        speaker.stop()
        talk.update { it.copy(problem = null) }
        when (val result = voiceInput.listen(voiceSettings.settings.first().listenLanguage)) {
            is ListenResult.Heard -> {
                // A short "yes" or "no" answers the question on screen.
                val waiting = talk.value.pending
                when (waiting?.let { SpokenAnswer.of(result.text) }) {
                    true -> resolve(confirmed = true, said = result.text)
                    false -> resolve(confirmed = false, said = result.text)
                    null -> ask(result.text)
                }
            }
            ListenResult.Cancelled -> Unit
            else -> talk.update { it.copy(problem = result) }
        }
    }

    private suspend fun ask(text: String) {
        talk.value = Talk(heard = text, reply = "")
        val id = conversationId ?: conversations.create(text).also { conversationId = it }
        val history = conversations.observeMessages(id).first().map { Turn(it.role, it.text) }
        conversations.addMessage(id, ChatRole.USER, text, byVoice = true)
        assistant.respond(text, history).collect { event ->
            when (event) {
                AssistantEvent.Thinking -> Unit
                is AssistantEvent.Partial -> talk.update { it.copy(reply = (it.reply ?: "") + event.text) }
                is AssistantEvent.Finished -> {
                    val saved = conversations.addMessage(id, ChatRole.ASSISTANT, event.text, event.label)
                    talk.update { it.copy(reply = event.text, pending = event.pending, choices = event.choices, source = event.label?.takeIf { l -> "\nhttps://" in l }?.substringBefore('\n')) }
                    say(saved, event.text)
                }
            }
        }
    }

    fun confirm() = launchResolve(confirmed = true)

    fun decline() = launchResolve(confirmed = false)

    private fun launchResolve(confirmed: Boolean) {
        if (job?.isActive == true) return
        job = viewModelScope.launch { resolve(confirmed, said = null) }
    }

    private suspend fun resolve(confirmed: Boolean, said: String?) {
        val action = talk.value.pending ?: return
        val id = conversationId ?: return
        talk.update { it.copy(heard = said ?: it.heard, source = null, pending = null, choices = emptyList()) }
        if (said != null) conversations.addMessage(id, ChatRole.USER, said, byVoice = true)
        val result = if (confirmed) assistant.confirm(action) else assistant.decline(action)
        val saved = conversations.addMessage(id, ChatRole.ASSISTANT, result.text, result.label)
        talk.update { it.copy(reply = result.text) }
        say(saved, result.text)
    }

    fun choose(choice: Choice) {
        if (choice !in talk.value.choices || job?.isActive == true) return
        val id = conversationId ?: return
        job = viewModelScope.launch {
            talk.update { it.copy(heard = choice.label, choices = emptyList()) }
            conversations.addMessage(id, ChatRole.USER, choice.label)
            val result = assistant.choose(choice)
            val saved = conversations.addMessage(id, ChatRole.ASSISTANT, result.text, result.label)
            talk.update { it.copy(reply = result.text, pending = result.pending, choices = result.choices) }
            say(saved, result.text)
        }
    }

    /** RoboFace always answers out loud. */
    private fun say(key: Long, text: String) {
        viewModelScope.launch {
            val rate = voiceSettings.settings.first().speechRate
            speaker.speak(SpeechText.forSpeech(text), key, SpeechText.languageOf(text), rate)
        }
    }

    override fun onCleared() {
        speaker.stop()
        voiceInput.cancel()
        if (job?.isActive == true) assistant.stop()
    }

    private companion object {
        const val SAID = "reminder_said"
    }
}
