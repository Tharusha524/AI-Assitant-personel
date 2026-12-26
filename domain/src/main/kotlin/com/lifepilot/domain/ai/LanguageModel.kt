package com.lifepilot.domain.ai

import kotlinx.coroutines.flow.StateFlow

enum class ChatRole(val wire: String) { SYSTEM("system"), USER("user"), ASSISTANT("assistant") }

data class ChatMessage(val role: ChatRole, val content: String)

data class GenerationRequest(
    val messages: List<ChatMessage>,
    /** A GBNF grammar that forces the shape of the answer (for example one JSON object). */
    val grammar: String? = null,
    /** 0 only reads the prompt into memory so a later request starting the same way is faster. */
    val maxTokens: Int = 256,
    /** 0 picks the most likely token every time: best for tool calls. */
    val temperature: Float = 0.7f,
)

enum class FinishReason { STOP, LENGTH, CANCELLED, PROMPT_TOO_LONG, ERROR, BAD_GRAMMAR }

data class GenerationResult(
    val text: String,
    val finish: FinishReason,
    val promptTokens: Int,
    val generatedTokens: Int,
    /** Tokens of the prompt that were already in memory from the previous request. */
    val reusedTokens: Int,
    val millis: Long,
)

/** What the engine is doing, for the UI. */
sealed interface EngineState {
    /** No model chosen, or the chosen file is gone. */
    data object NoModel : EngineState

    /** A model is chosen but not in memory (it loads on first use, and unloads when idle). */
    data object Idle : EngineState
    data object Loading : EngineState
    data class Ready(val info: LoadedModelInfo) : EngineState
    data class Failed(val message: String) : EngineState
}

data class LoadedModelInfo(
    val description: String,
    val parameters: Long,
    val sizeBytes: Long,
    val trainedContext: Int,
    val context: Int,
    val hasChatTemplate: Boolean,
)

/**
 * A local language model. The model is loaded only when needed and unloaded after a while
 * without use, so it never sits in memory in the background.
 */
interface LanguageModel {
    val state: StateFlow<EngineState>

    /**
     * Generates a reply. [onText] receives text as it arrives (on a background thread).
     * Throws [ModelUnavailableException] if no model can be loaded.
     */
    suspend fun generate(request: GenerationRequest, onText: (String) -> Unit = {}): GenerationResult

    /** Stops a running [generate] as soon as possible. */
    fun cancel()

    /** Frees the model's memory now. */
    suspend fun unload()
}

class ModelUnavailableException(message: String) : Exception(message)
