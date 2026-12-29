package com.lifepilot.core.llm

/** Receives generated text from native code. Return false to stop. */
internal fun interface TokenSink {
    fun onToken(text: String): Boolean
}

/** The JNI functions in lifepilot_llm.cpp. Call only from [LlamaEngine]'s single thread. */
internal object LlamaNative {
    @Volatile private var loaded = false

    /** Loads the native libraries once. Returns false if this phone cannot run them. */
    @Synchronized
    fun ensureLoaded(nativeLibDir: String): Boolean {
        if (loaded) return true
        return try {
            System.loadLibrary("lifepilot_llm")
            init(nativeLibDir)
            loaded = true
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    external fun init(nativeLibDir: String)
    external fun lastError(): String
    external fun systemInfo(): String

    /** Returns a handle, or 0 on failure (see [lastError]). */
    external fun load(path: String, nCtx: Int, nThreads: Int, nThreadsBatch: Int): Long
    external fun free(handle: Long)
    external fun cancel(handle: Long)

    /** Lines: description, parameters, size, trained context, context, has template (1/0). */
    external fun info(handle: Long): String?

    /** The conversation formatted with the model's chat template, or null if it has none. */
    external fun formatChat(handle: Long, roles: Array<String>, contents: Array<String>): String?

    /** Returns {finish reason, prompt tokens, generated tokens, reused tokens}. */
    external fun generate(
        handle: Long,
        prompt: String,
        grammar: String?,
        maxTokens: Int,
        temperature: Float,
        seed: Int,
        sink: TokenSink,
    ): IntArray

    /** Loads a meaning-search model; a handle, or 0 if it cannot be loaded or is another kind. */
    external fun embedLoad(path: String, nThreads: Int): Long
    external fun embedFree(handle: Long)

    /** The text as numbers, scaled to length 1; null on failure. */
    external fun embed(handle: Long, text: String): FloatArray?
}
