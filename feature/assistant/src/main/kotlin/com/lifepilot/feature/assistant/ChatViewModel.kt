package com.lifepilot.feature.assistant

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.agent.Assistant
import com.lifepilot.agent.AssistantEvent
import com.lifepilot.agent.Choice
import com.lifepilot.agent.PendingAction
import com.lifepilot.agent.Turn
import com.lifepilot.agent.knowledge.AssistantMode
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.ConversationRepository
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.StoredMessage
import com.lifepilot.domain.voice.ListenResult
import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.SpeakResult
import com.lifepilot.domain.voice.VoiceInput
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechText
import com.lifepilot.domain.voice.VoiceSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A reply being written right now (not saved until finished). */
data class LiveReply(val text: String, val thinking: Boolean)

data class ChatUiState(
    val conversationId: Long? = null,
    val messages: List<StoredMessage> = emptyList(),
    val live: LiveReply? = null,
    /** A sensitive action waiting for Confirm or Cancel, shown under the last message. */
    val pending: PendingAction? = null,
    /** "Which one?" answers, one button each, shown under the last message. */
    val choices: List<Choice> = emptyList(),
    val engine: EngineState = EngineState.Idle,
    val mode: AssistantMode = AssistantMode.CHAT,
    /** The message being read aloud, if any. */
    val speakingId: Long? = null,
    /** Why the last "read aloud" could not speak, shown once. */
    val voiceProblem: SpeakResult? = null,
    /** The microphone: idle, listening (with a sound level) or writing down what was said. */
    val listen: ListenState = ListenState.Idle,
    /** What the user just said, to put in the message box once. */
    val heard: String? = null,
    /** Why the last "talk" did not give any text, shown once. */
    val listenProblem: ListenResult? = null,
) {
    val busy: Boolean get() = live != null
    val listening: Boolean get() = listen != ListenState.Idle
}

private data class VoiceUi(
    val speakingId: Long?,
    val problem: SpeakResult?,
    val listen: ListenState,
    val heard: String?,
    val listenProblem: ListenResult?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val assistant: Assistant,
    private val conversations: ConversationRepository,
    model: LanguageModel,
    private val speaker: Speaker,
    private val voiceSettings: VoiceSettingsRepository,
    private val voiceInput: VoiceInput,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val conversationId = MutableStateFlow(savedState.get<Long>(KEY_CONVERSATION))
    private val live = MutableStateFlow<LiveReply?>(null)
    /** What the last reply asked the user to tap: a yes/no or one of several items. */
    private data class Awaiting(val pending: PendingAction? = null, val choices: List<Choice> = emptyList())

    private val awaiting = MutableStateFlow(Awaiting())
    private val mode = MutableStateFlow(savedState.get<String>(KEY_MODE)?.let { m -> AssistantMode.entries.firstOrNull { it.name == m } } ?: AssistantMode.CHAT)
    private var job: Job? = null
    private var speech: Job? = null
    private val voiceProblem = MutableStateFlow<SpeakResult?>(null)
    private val heard = MutableStateFlow<String?>(null)
    private val listenProblem = MutableStateFlow<ListenResult?>(null)
    /** The message box holds words the user spoke, so the answer is spoken too. */
    private var fromVoice = false
    private val voice = combine(speaker.state, voiceProblem, voiceInput.state, heard, listenProblem) { speaking, problem, listen, said, listenIssue ->
        VoiceUi((speaking as? SpeakerState.Speaking)?.key, problem, listen, said, listenIssue)
    }

    val state: StateFlow<ChatUiState> = combine(
        combine(conversationId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else conversations.observeMessages(id) }, conversationId, ::Pair),
        live,
        awaiting,
        combine(model.state, mode, ::Pair),
        voice,
    ) { (messages, id), liveReply, waiting, (engine, currentMode), v ->
        ChatUiState(id, messages, liveReply, waiting.pending, waiting.choices, engine, currentMode, v.speakingId, v.problem, v.listen, v.heard, v.listenProblem)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    /** Reads [message] aloud, or stops it if it is the one being read. */
    fun readAloud(message: StoredMessage) {
        if (state.value.speakingId == message.id) {
            speaker.stop()
            return
        }
        speak(message.id, message.text, reportProblems = true)
    }

    fun clearVoiceProblem() {
        voiceProblem.value = null
    }

    private fun speak(id: Long, text: String, reportProblems: Boolean) {
        speech?.cancel()
        speech = viewModelScope.launch {
            val rate = voiceSettings.settings.first().speechRate
            val result = speaker.speak(SpeechText.forSpeech(text), id, SpeechText.languageOf(text), rate)
            if (reportProblems && result in PROBLEMS) voiceProblem.value = result
        }
    }

    /** A new reply is read aloud when the user asked by voice or turned on "Speak replies". */
    private suspend fun spoken(id: Long, text: String, askedByVoice: Boolean = false) {
        if (askedByVoice || voiceSettings.settings.first().speakReplies) speak(id, text, reportProblems = false)
    }

    /** Listens once (the screen has checked the microphone permission). */
    fun listen() {
        if (state.value.busy || state.value.listening) return
        speaker.stop()
        viewModelScope.launch {
            when (val result = voiceInput.listen(voiceSettings.settings.first().listenLanguage)) {
                is ListenResult.Heard -> heard.value = result.text
                ListenResult.Cancelled -> Unit
                else -> listenProblem.value = result
            }
        }
    }

    fun finishListening() = voiceInput.finish()

    fun cancelListening() = voiceInput.cancel()

    /** The screen put the spoken words in the message box. */
    fun heardShown() {
        heard.value = null
        fromVoice = true
    }

    fun showListenProblem(problem: ListenResult) {
        listenProblem.value = problem
    }

    fun clearListenProblem() {
        listenProblem.value = null
    }

    /** Chat, my files, study or code; the next message is answered in this mode. */
    fun setMode(newMode: AssistantMode) {
        if (state.value.busy) return
        mode.value = newMode
        savedState[KEY_MODE] = newMode.name
    }

    fun open(id: Long?) {
        if (state.value.busy) return
        if (id != conversationId.value) speaker.stop()
        awaiting.value = Awaiting()
        conversationId.value = id
        savedState[KEY_CONVERSATION] = id
    }

    fun send(text: String) {
        val message = text.trim()
        if (message.isEmpty() || state.value.busy) return
        awaiting.value = Awaiting()
        speaker.stop()
        val askedByVoice = fromVoice
        fromVoice = false
        job = viewModelScope.launch {
            val id = conversationId.value ?: conversations.create(message).also { open(it) }
            // History for the model: earlier messages of this conversation, oldest first.
            val history = conversations.observeMessages(id).first().map { Turn(it.role, it.text) }
            conversations.addMessage(id, ChatRole.USER, message, byVoice = askedByVoice)
            live.value = LiveReply("", thinking = true)
            try {
                assistant.respond(message, history, mode.value).collect { event ->
                    when (event) {
                        AssistantEvent.Thinking -> live.value = LiveReply("", thinking = true)
                        is AssistantEvent.Partial -> live.update { LiveReply((it?.text ?: "") + event.text, thinking = false) }
                        is AssistantEvent.Finished -> {
                            val saved = conversations.addMessage(id, ChatRole.ASSISTANT, event.text, event.label)
                            awaiting.value = Awaiting(event.pending, event.choices)
                            spoken(saved, event.text, askedByVoice)
                        }
                    }
                }
            } finally {
                live.value = null
            }
        }
    }

    fun stop() {
        assistant.stop()
    }

    /** Called when the chat is shown: gets the model ready before the first message. */
    fun warmUp() {
        if (state.value.busy) return
        viewModelScope.launch { assistant.warmUp() }
    }

    fun confirm() = resolve(confirmed = true)

    fun decline() = resolve(confirmed = false)

    private fun resolve(confirmed: Boolean) {
        val action = awaiting.value.pending ?: return
        val id = conversationId.value ?: return
        awaiting.value = Awaiting()
        viewModelScope.launch {
            val result = if (confirmed) assistant.confirm(action) else assistant.decline(action)
            spoken(conversations.addMessage(id, ChatRole.ASSISTANT, result.text, result.label), result.text)
        }
    }

    /** The user tapped one of the "which one?" buttons; it reads in the chat as their answer. */
    fun choose(choice: Choice) {
        if (choice !in awaiting.value.choices) return
        val id = conversationId.value ?: return
        awaiting.value = Awaiting()
        viewModelScope.launch {
            conversations.addMessage(id, ChatRole.USER, choice.label)
            val result = assistant.choose(choice)
            spoken(conversations.addMessage(id, ChatRole.ASSISTANT, result.text, result.label), result.text)
            awaiting.value = Awaiting(result.pending, result.choices)
        }
    }

    override fun onCleared() {
        speaker.stop()
        voiceInput.cancel()
    }

    private companion object {
        val PROBLEMS = setOf(SpeakResult.NO_ENGINE, SpeakResult.NO_VOICE, SpeakResult.FAILED)
        const val KEY_CONVERSATION = "conversation"
        const val KEY_MODE = "mode"
    }
}
