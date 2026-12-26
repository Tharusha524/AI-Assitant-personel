package com.lifepilot.core.llm

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.util.Log
import android.content.res.Configuration
import androidx.core.content.getSystemService
import com.lifepilot.domain.ai.AiSettings
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.ai.ChatMessage
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.FinishReason
import com.lifepilot.domain.ai.GenerationRequest
import com.lifepilot.domain.ai.GenerationResult
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.LoadedModelInfo
import com.lifepilot.domain.ai.ModelUnavailableException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs a GGUF model with llama.cpp on the phone's CPU.
 *
 * - Loaded on first use, never at app start.
 * - Unloaded after [AiSettings.unloadAfterMinutes] without use, when Android is short of
 *   memory, and when the model or its settings change.
 * - Refuses to load when free memory is clearly too low, instead of letting Android kill the app.
 * - All native calls run on one thread, one request at a time.
 */
@Singleton
class LlamaEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: AiSettingsRepository,
) : LanguageModel {

    private val thread = Executors.newSingleThreadExecutor { Thread(it, "llama").apply { priority = Thread.NORM_PRIORITY } }
    private val dispatcher = thread.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    override val state: StateFlow<EngineState> = _state.asStateFlow()

    /** Native handle of the loaded model, or 0. Read from other threads only to cancel. */
    private val handle = AtomicLong(0)
    private var loadedKey: LoadKey? = null
    private var unloadJob: Job? = null

    private data class LoadKey(val file: String, val context: Int, val threads: Int, val batchThreads: Int)

    init {
        scope.launch {
            val initial = settingsRepository.settings.first()
            _state.value = if (modelFile(initial) == null) EngineState.NoModel else EngineState.Idle
            // A different model, context or thread count takes effect on next use.
            settingsRepository.settings
                .map { Triple(it.activeModelFile, it.contextSize, it.threads) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    mutex.withLock { freeNow() }
                    _state.value = if (modelFile(settingsRepository.settings.first()) == null) EngineState.NoModel else EngineState.Idle
                }
        }
        context.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                // The app is in the background and Android wants memory back: give it the model.
                // "Running low" levels arrive while the user is chatting on a small phone; the
                // model is what they are using then, so it stays until the idle timer.
                Log.i(TAG, "trim memory level=$level")
                @Suppress("DEPRECATION")
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    scope.launch { mutex.withLock { freeNow() } }
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                Log.i(TAG, "low memory")
                scope.launch { mutex.withLock { freeNow() } }
            }
        })
    }

    override suspend fun generate(request: GenerationRequest, onText: (String) -> Unit): GenerationResult = mutex.withLock {
        unloadJob?.cancel()
        val settings = settingsRepository.settings.first()
        val h = withContext(dispatcher) { ensureLoaded(settings) }
        try {
            run(h, request, onText)
        } finally {
            scheduleUnload(settings)
        }
    }

    private suspend fun run(h: Long, request: GenerationRequest, onText: (String) -> Unit): GenerationResult = coroutineScope {
        var finished = false
        // If the caller is cancelled (screen closed), stop the native loop too.
        val watcher = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                if (!finished) LlamaNative.cancel(h)
            }
        }
        val result = withContext(dispatcher) {
            val formatted = format(h, request.messages)
            // A prompt-only request ends exactly at its last text, without the template's
            // "assistant starts here" tail, so it is the start of every later full prompt.
            val prompt = if (request.maxTokens == 0) formatted.endingAt(request.messages.last().content) else formatted
            val text = StringBuilder()
            val start = System.nanoTime()
            val raw = LlamaNative.generate(
                h,
                prompt,
                request.grammar,
                request.maxTokens,
                request.temperature,
                (System.nanoTime() and 0x7fffffff).toInt(),
            ) { piece ->
                text.append(piece)
                runCatching { onText(piece) }
                true
            }
            GenerationResult(
                text = text.toString(),
                finish = FinishReason.entries.getOrElse(raw[0]) { FinishReason.ERROR },
                promptTokens = raw[1],
                generatedTokens = raw[2],
                reusedTokens = raw[3],
                millis = (System.nanoTime() - start) / 1_000_000,
            ).also {
                // Numbers only; what the user wrote is never logged.
                Log.i(TAG, "prompt=${it.promptTokens} reused=${it.reusedTokens} generated=${it.generatedTokens} ms=${it.millis} finish=${it.finish}")
            }
        }
        finished = true
        watcher.cancel()
        result
    }

    override fun cancel() {
        val h = handle.get()
        if (h != 0L) LlamaNative.cancel(h)
    }

    /** Waits for a running request to finish, then frees the model. */
    override suspend fun unload() = mutex.withLock { freeNow() }

    private suspend fun freeNow() {
        withContext(dispatcher) {
            val h = handle.getAndSet(0)
            if (h != 0L) LlamaNative.free(h)
            loadedKey = null
            if (_state.value is EngineState.Ready) _state.value = EngineState.Idle
        }
    }

    // ---- On the llama thread only.

    private fun ensureLoaded(settings: AiSettings): Long {
        val file = modelFile(settings)
        if (file == null) {
            _state.value = EngineState.NoModel
            throw ModelUnavailableException("No AI model is set up yet. Add one in More > AI models.")
        }
        val threads = threadsFor(settings)
        val key = // Measured on a Galaxy A21s (8 equal cores): 8 threads read the prompt slower than 4.
        LoadKey(file.absolutePath, settings.contextSize, threads, threads)
        val current = handle.get()
        if (current != 0L && key == loadedKey) return current
        if (current != 0L) {
            LlamaNative.free(current)
            handle.set(0)
        }

        _state.value = EngineState.Loading
        if (!LlamaNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)) {
            return fail("The AI engine does not run on this phone's processor.")
        }
        memoryProblem(file, settings.contextSize)?.let { return fail(it) }

        val loadStart = System.nanoTime()
        val h = LlamaNative.load(key.file, key.context, key.threads, key.batchThreads)
        Log.i(TAG, "load ms=${(System.nanoTime() - loadStart) / 1_000_000} ctx=${key.context} threads=${key.threads}/${key.batchThreads} ok=${h != 0L}")
        if (h == 0L) return fail(LlamaNative.lastError().ifBlank { "The model could not be loaded." })
        handle.set(h)
        loadedKey = key
        _state.value = EngineState.Ready(parseInfo(LlamaNative.info(h)))
        return h
    }

    private fun fail(message: String): Nothing {
        _state.value = EngineState.Failed(message)
        throw ModelUnavailableException(message)
    }

    private fun format(h: Long, messages: List<ChatMessage>): String =
        LlamaNative.formatChat(h, messages.map { it.role.wire }.toTypedArray(), messages.map { it.content }.toTypedArray())
            ?.let(::withoutThinking)
            ?: buildString {
                // A model without a chat template: a plain layout most instruction models follow.
                messages.forEach { m ->
                    append(
                        when (m.role) {
                            ChatRole.SYSTEM -> "### System:\n"
                            ChatRole.USER -> "### User:\n"
                            ChatRole.ASSISTANT -> "### Assistant:\n"
                        },
                    )
                    append(m.content).append("\n\n")
                }
                append("### Assistant:\n")
            }

    /**
     * Qwen3-family models "think" at length before answering unless the answer starts with an
     * empty think block. That is slow on a phone and fights the JSON grammar, so it is turned off.
     */
    private fun withoutThinking(prompt: String): String {
        val description = (_state.value as? EngineState.Ready)?.info?.description.orEmpty().lowercase()
        return if (description.startsWith("qwen3") && prompt.endsWith("<|im_start|>assistant\n")) {
            prompt + "<think>\n\n</think>\n\n"
        } else {
            prompt
        }
    }

    private fun scheduleUnload(settings: AiSettings) {
        unloadJob?.cancel()
        val minutes = if (settings.batterySaver) 1 else settings.unloadAfterMinutes.coerceAtLeast(1)
        unloadJob = scope.launch {
            delay(minutes * 60_000L)
            mutex.withLock { freeNow() }
        }
    }

    private fun modelFile(settings: AiSettings): File? =
        settings.activeModelFile?.let { File(ModelFiles.directory(context), it) }?.takeIf { it.isFile }

    /**
     * Free memory is checked before loading. The weights are memory-mapped, so Android can page
     * them, but a phone with far less free memory than the model would thrash or kill the app.
     */
    private fun memoryProblem(file: File, contextSize: Int): String? {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService<ActivityManager>()?.getMemoryInfo(info) ?: return null
        val needed = ModelFiles.estimatedRamBytes(file.length(), contextSize)
        if (info.lowMemory || info.availMem < needed) {
            val freeMb = info.availMem / (1024 * 1024)
            val neededMb = needed / (1024 * 1024)
            return "Not enough free memory: this model needs about $neededMb MB and $freeMb MB is free. " +
                "Close other apps, choose a smaller context size, or use a smaller model."
        }
        return null
    }

    private fun threadsFor(settings: AiSettings): Int {
        if (settings.threads > 0) return settings.threads
        val cores = Runtime.getRuntime().availableProcessors()
        val auto = when {
            cores >= 8 -> 4
            cores >= 4 -> cores / 2
            else -> 1
        }
        return if (settings.batterySaver) (auto / 2).coerceAtLeast(1) else auto
    }

    private fun parseInfo(raw: String?): LoadedModelInfo {
        val lines = raw?.split('\n').orEmpty()
        return LoadedModelInfo(
            description = lines.getOrNull(0).orEmpty(),
            parameters = lines.getOrNull(1)?.toLongOrNull() ?: 0,
            sizeBytes = lines.getOrNull(2)?.toLongOrNull() ?: 0,
            trainedContext = lines.getOrNull(3)?.toIntOrNull() ?: 0,
            context = lines.getOrNull(4)?.toIntOrNull() ?: 0,
            hasChatTemplate = lines.getOrNull(5) == "1",
        )
    }
}

/** Where model files live and how much memory they need. */
object ModelFiles {
    /** Inside the app's private storage: removed with the app, never in backups. */
    fun directory(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }

    /**
     * Weights, plus context memory (up to about 40 KB per token for 0.5–2B models at 16-bit),
     * plus working buffers. Rough on purpose: it only has to catch clearly impossible cases.
     */
    fun estimatedRamBytes(fileBytes: Long, contextSize: Int): Long =
        fileBytes + contextSize * 40_000L + 200L * 1024 * 1024
}

private const val TAG = "LifePilotAI"

private fun String.endingAt(text: String): String {
    val at = lastIndexOf(text)
    return if (at < 0 || text.isEmpty()) this else substring(0, at + text.length)
}
