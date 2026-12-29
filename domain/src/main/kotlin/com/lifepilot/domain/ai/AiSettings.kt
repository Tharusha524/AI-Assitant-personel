package com.lifepilot.domain.ai

import kotlinx.coroutines.flow.Flow

/** User choices for the local AI. */
data class AiSettings(
    /** File name of the active model inside the app's model folder, or null for none. */
    val activeModelFile: String? = null,
    /** Tokens the model can see at once. Bigger remembers more of the chat but needs more memory. */
    val contextSize: Int = DEFAULT_CONTEXT,
    /** CPU threads; 0 means chosen automatically. */
    val threads: Int = 0,
    /** Minutes without use before the model is taken out of memory. */
    val unloadAfterMinutes: Int = DEFAULT_UNLOAD_MINUTES,
    /** Shorter answers and earlier unloading, to save battery. */
    val batterySaver: Boolean = false,
    /** Language the assistant answers in. */
    val replyLanguage: ReplyLanguage = ReplyLanguage.SAME_AS_USER,
    /** Look knowledge questions up in Wikipedia. Sends the search words over the internet, so it is off until the user turns it on. */
    val onlineLookup: Boolean = false,
) {
    companion object {
        const val DEFAULT_CONTEXT = 2048
        const val DEFAULT_UNLOAD_MINUTES = 5
        val CONTEXT_CHOICES = listOf(1024, 2048, 4096)
        val UNLOAD_CHOICES = listOf(1, 5, 15)
    }
}

enum class ReplyLanguage { SAME_AS_USER, ENGLISH, SINHALA }

interface AiSettingsRepository {
    val settings: Flow<AiSettings>

    suspend fun setActiveModel(fileName: String?)
    suspend fun setContextSize(tokens: Int)
    suspend fun setThreads(threads: Int)
    suspend fun setUnloadAfterMinutes(minutes: Int)
    suspend fun setBatterySaver(enabled: Boolean)
    suspend fun setReplyLanguage(language: ReplyLanguage)
    suspend fun setOnlineLookup(enabled: Boolean)
}
