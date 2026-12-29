package com.lifepilot.core.llm

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.core.content.getSystemService
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.ai.LanguageModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** A model file stored in the app. */
data class InstalledModel(
    val fileName: String,
    val sizeBytes: Long,
    val info: GgufInfo?,
    val active: Boolean,
) {
    /** Memory needed at the default context size, roughly. */
    fun estimatedRamBytes(contextSize: Int): Long = ModelFiles.estimatedRamBytes(sizeBytes, contextSize)
}

/** What this phone has, to tell the user honestly which models can run. */
data class DeviceCapacity(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val freeStorageBytes: Long,
    val cpuCores: Int,
    val supported64Bit: Boolean,
    /** Faster int8 maths (ARMv8.2 dot product); without it models run, only slower. */
    val hasDotProduct: Boolean,
)

sealed interface ImportState {
    data object Idle : ImportState
    data class Copying(val fileName: String, val copiedBytes: Long, val totalBytes: Long) : ImportState
    data class Done(val fileName: String) : ImportState
    data class Failed(val message: String) : ImportState
}

/**
 * Adds, lists, activates and deletes GGUF models. Models live in the app's private storage;
 * nothing is downloaded or uploaded here (see [ModelCatalog] for the optional downloads).
 */
@Singleton
class ModelManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: AiSettingsRepository,
    private val engine: LanguageModel,
) {
    private val _import = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _import.asStateFlow()

    private val infoCache = mutableMapOf<Pair<String, Long>, GgufInfo?>()

    suspend fun installed(): List<InstalledModel> = withContext(Dispatchers.IO) {
        val active = settings.settings.first().activeModelFile
        ModelFiles.directory(context).listFiles { f -> f.isFile && f.name.endsWith(".gguf", ignoreCase = true) }
            .orEmpty()
            .sortedBy { it.name.lowercase() }
            .map { file ->
                val info = synchronized(infoCache) {
                    infoCache.getOrPut(file.name to file.length()) { runCatching { file.inputStream().use(GgufReader::read) }.getOrNull() }
                }
                InstalledModel(file.name, file.length(), info, active = file.name == active)
            }
    }

    fun capacity(): DeviceCapacity {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService<ActivityManager>()?.getMemoryInfo(memory)
        val cpuFeatures = runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("")
        return DeviceCapacity(
            totalRamBytes = memory.totalMem,
            availableRamBytes = memory.availMem,
            freeStorageBytes = StatFs(context.filesDir.absolutePath).availableBytes,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            supported64Bit = Build.SUPPORTED_ABIS.contains("arm64-v8a"),
            hasDotProduct = Regex("\\basimddp\\b").containsMatchIn(cpuFeatures),
        )
    }

    /**
     * Copies a GGUF file the user picked into the app. The header is checked first, and free
     * space too, so a wrong file or a full phone fails at once instead of after a long copy.
     */
    suspend fun import(uri: Uri): ImportState = withContext(Dispatchers.IO) {
        val result = try {
            val resolver = context.contentResolver
            val (displayName, size) = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) (c.getString(0) ?: "model.gguf") to (if (c.isNull(1)) -1L else c.getLong(1)) else null
            } ?: ("model.gguf" to -1L)

            val header = resolver.openInputStream(uri)?.use(GgufReader::read) ?: throw IOException("The file could not be opened.")
            if (header.isTextEmbedder) return@withContext fail("This model is for search by meaning. Add it lower on this page, under Search by meaning.")

            val freeAfter = StatFs(context.filesDir.absolutePath).availableBytes - size
            if (size > 0 && freeAfter < STORAGE_MARGIN) {
                return@withContext fail("Not enough storage: the model needs ${mb(size)} MB and the phone has ${mb(size + freeAfter)} MB free.")
            }

            val name = safeName(displayName)
            val dir = ModelFiles.directory(context)
            val target = File(dir, name)
            if (target.exists()) return@withContext fail("A model named $name is already added.")
            val partial = File(dir, "$name.part")
            try {
                resolver.openInputStream(uri)?.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(1024 * 1024)
                        var copied = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            copied += n
                            _import.value = ImportState.Copying(name, copied, size)
                        }
                    }
                } ?: throw IOException("The file could not be opened.")
                if (!partial.renameTo(target)) throw IOException("The model could not be saved.")
            } finally {
                partial.delete()
            }
            // The first model added becomes the active one.
            if (settings.settings.first().activeModelFile == null) settings.setActiveModel(name)
            ImportState.Done(name)
        } catch (e: NotGgufException) {
            ImportState.Failed(e.message ?: "This is not a GGUF model file.")
        } catch (e: IOException) {
            ImportState.Failed("The model could not be copied: ${e.message ?: "storage error"}.")
        } catch (e: SecurityException) {
            ImportState.Failed("LifePilot was not allowed to read that file.")
        }
        _import.value = result
        result
    }

    fun clearImportState() {
        _import.value = ImportState.Idle
    }

    suspend fun activate(fileName: String?) = settings.setActiveModel(fileName)

    /** Deletes the file. If it was the active model, it is unloaded first and none is active. */
    suspend fun delete(fileName: String) {
        if (settings.settings.first().activeModelFile == fileName) {
            settings.setActiveModel(null)
            engine.unload()
        }
        withContext(Dispatchers.IO) { File(ModelFiles.directory(context), File(fileName).name).delete() }
    }

    private fun fail(message: String): ImportState = ImportState.Failed(message).also { _import.value = it }

    private fun mb(bytes: Long) = bytes / (1024 * 1024)

    companion object {
        /** Space left free after a model is added, so the phone keeps working. */
        private const val STORAGE_MARGIN = 300L * 1024 * 1024

        /** A plain file name: no folders, only safe characters, ending in .gguf. */
        fun safeName(displayName: String): String {
            val base = File(displayName).name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').take(120)
            val withExt = if (base.endsWith(".gguf", ignoreCase = true)) base else "$base.gguf"
            return withExt.ifEmpty { "model.gguf" }
        }
    }
}
