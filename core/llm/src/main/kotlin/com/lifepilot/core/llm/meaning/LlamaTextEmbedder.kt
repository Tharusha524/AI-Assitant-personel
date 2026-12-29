package com.lifepilot.core.llm.meaning

import android.app.ActivityManager
import android.content.Context
import androidx.core.content.getSystemService
import com.lifepilot.core.llm.LlamaNative
import com.lifepilot.domain.knowledge.TextEmbedder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the small meaning model with llama.cpp. Loaded on first use and taken out of memory
 * after a minute without use, like the speech model.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LlamaTextEmbedder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val models: MeaningModels,
) : TextEmbedder {
    /** One native call at a time. */
    private val thread = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + thread)
    private var handle = 0L
    private var loadedId: String? = null
    private var unloadJob: Job? = null

    override suspend fun modelId(): String? = withContext(Dispatchers.IO) { models.current()?.let(::id) }

    // The E5 models were trained with these two words in front.
    override suspend fun passage(text: String): FloatArray? = embed("passage: $text")
    override suspend fun query(text: String): FloatArray? = embed("query: $text")

    private suspend fun embed(text: String): FloatArray? = withContext(thread) {
        unloadJob?.cancel()
        try {
            if (load()) LlamaNative.embed(handle, text) else null
        } finally {
            unloadJob = scope.launch {
                delay(UNLOAD_AFTER_MS)
                release()
            }
        }
    }

    /** Only on [thread]. */
    private fun load(): Boolean {
        val file = models.current()
        if (file == null) {
            release()
            return false
        }
        if (handle != 0L && loadedId == id(file)) return true
        release()
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService<ActivityManager>()?.getMemoryInfo(memory)
        if (memory.lowMemory || memory.availMem < file.length() + WORKING_MEMORY) return false
        if (!LlamaNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)) return false
        handle = LlamaNative.embedLoad(file.absolutePath, threads())
        loadedId = id(file)
        return handle != 0L
    }

    private fun release() {
        if (handle != 0L) LlamaNative.embedFree(handle)
        handle = 0L
        loadedId = null
    }

    private fun threads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

    private fun id(file: File) = "${file.name}:${file.length()}:${file.lastModified()}"

    private companion object {
        const val UNLOAD_AFTER_MS = 60_000L
        const val WORKING_MEMORY = 100L * 1024 * 1024
    }
}
