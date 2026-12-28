package com.lifepilot.core.llm.whisper

/** The JNI functions in lifepilot_whisper.cpp. Call only from [WhisperTranscriber]'s single thread. */
internal object WhisperNative {
    @Volatile private var loaded = false

    /** Loads the native library once. Returns false if this phone cannot run it. */
    @Synchronized
    fun ensureLoaded(nativeLibDir: String): Boolean {
        if (loaded) return true
        return try {
            System.loadLibrary("lifepilot_whisper")
            init(nativeLibDir)
            loaded = true
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    external fun init(nativeLibDir: String)

    /** Returns a handle, or 0 if the file is not a speech model this app can read. */
    external fun load(path: String): Long
    external fun free(handle: Long)
    external fun cancel(handle: Long)

    /** UTF-8 text, or null on failure or cancel. [audioCtx] 0 means the model's full window; [expect] lists likely words. */
    external fun transcribe(handle: Long, samples: FloatArray, language: String, threads: Int, audioCtx: Int, expect: String?): ByteArray?
}
