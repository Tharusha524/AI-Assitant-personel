package com.lifepilot.feature.assistant

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.agent.Assistant
import com.lifepilot.agent.AssistantEvent
import com.lifepilot.agent.Choice
import com.lifepilot.agent.PendingAction
import com.lifepilot.agent.Turn
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.ConversationRepository
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.StoredMessage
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
) {
    val busy: Boolean get() = live != null
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val assistant: Assistant,
    private val conversations: ConversationRepository,
    model: LanguageModel,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val conversationId = MutableStateFlow(savedState.get<Long>(KEY_CONVERSATION))
    private val live = MutableStateFlow<LiveReply?>(null)
    /** What the last reply asked the user to tap: a yes/no or one of several items. */
    private data class Awaiting(val pending: PendingAction? = null, val choices: List<Choice> = emptyList())

    private val awaiting = MutableStateFlow(Awaiting())
    private var job: Job? = null

    val state: StateFlow<ChatUiState> = combine(
        conversationId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else conversations.observeMessages(id) },
        conversationId,
        live,
        awaiting,
        model.state,
    ) { messages, id, liveReply, waiting, engine ->
        ChatUiState(id, messages, liveReply, waiting.pending, waiting.choices, engine)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatUiState())

    fun open(id: Long?) {
        if (state.value.busy) return
        awaiting.value = Awaiting()
        conversationId.value = id
        savedState[KEY_CONVERSATION] = id
    }

    fun send(text: String) {
        val message = text.trim()
        if (message.isEmpty() || state.value.busy) return
        awaiting.value = Awaiting()
        job = viewModelScope.launch {
            val id = conversationId.value ?: conversations.create(message).also { open(it) }
            // History for the model: earlier messages of this conversation, oldest first.
            val history = conversations.observeMessages(id).first().map { Turn(it.role, it.text) }
            conversations.addMessage(id, ChatRole.USER, message)
            live.value = LiveReply("", thinking = true)
            try {
                assistant.respond(message, history).collect { event ->
                    when (event) {
                        AssistantEvent.Thinking -> live.value = LiveReply("", thinking = true)
                        is AssistantEvent.Partial -> live.update { LiveReply((it?.text ?: "") + event.text, thinking = false) }
                        is AssistantEvent.Finished -> {
                            conversations.addMessage(id, ChatRole.ASSISTANT, event.text, event.label)
                            awaiting.value = Awaiting(event.pending, event.choices)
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
            conversations.addMessage(id, ChatRole.ASSISTANT, result.text, result.label)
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
            conversations.addMessage(id, ChatRole.ASSISTANT, result.text, result.label)
            awaiting.value = Awaiting(result.pending, result.choices)
        }
    }

    private companion object {
        const val KEY_CONVERSATION = "conversation"
    }
}
