package com.lifepilot.core.llm.whisper

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.lifepilot.core.llm.ImportState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** The speech model on this phone. */
data class SpeechModel(val fileName: String, val sizeBytes: Long) {
    /** Readable name from the usual file names: "ggml-base-q5_1.bin" -> "base". */
    val label: String get() = fileName.removePrefix("ggml-").substringBefore('.').substringBefore("-q")
}

/**
 * Keeps one Whisper speech model in the app's private folder (files/speech). Speech models are
 * separate from text models: different files, and only one is needed.
 */
@Singleton
class SpeechModels @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val _import = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _import.asStateFlow()

    /** Bumped when the model changes, so a loaded one is reloaded. */
    @Volatile var version = 0
        private set

    fun directory(): File = File(context.filesDir, "speech").apply { mkdirs() }

    suspend fun installed(): SpeechModel? = withContext(Dispatchers.IO) { current()?.let { SpeechModel(it.name, it.length()) } }

    internal fun current(): File? = directory().listFiles()
        ?.filter { it.isFile && it.name.endsWith(".bin") && isWhisper(it) }
        ?.maxByOrNull { it.lastModified() }

    /** Copies a Whisper model the user picked; replaces the one before only when the copy worked. */
    suspend fun import(uri: Uri): ImportState = withContext(Dispatchers.IO) {
        val result = try {
            val resolver = context.contentResolver
            val (displayName, size) = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) (c.getString(0) ?: "speech.bin") to (if (c.isNull(1)) -1L else c.getLong(1)) else null
            } ?: ("speech.bin" to -1L)
            val ok = resolver.openInputStream(uri)?.use(::hasWhisperMagic) ?: throw IOException("The file could not be opened.")
            if (!ok) return@withContext fail("This is not a Whisper speech model (ggml .bin file).")
            if (size > 0 && StatFs(context.filesDir.absolutePath).availableBytes - size < STORAGE_MARGIN) {
                return@withContext fail("Not enough storage for the speech model.")
            }
            val name = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").let { if (it.endsWith(".bin")) it else "$it.bin" }
            val dir = directory()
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
                dir.listFiles()?.filter { it.name.endsWith(".bin") }?.forEach { it.delete() }
                if (!partial.renameTo(File(dir, name))) throw IOException("The model could not be saved.")
                version++
            } finally {
                partial.delete()
            }
            ImportState.Done(name)
        } catch (e: IOException) {
            ImportState.Failed("The speech model could not be copied: ${e.message ?: "storage error"}.")
        } catch (_: SecurityException) {
            ImportState.Failed("LifePilot was not allowed to read that file.")
        }
        _import.value = result
        result
    }

    suspend fun delete() = withContext(Dispatchers.IO) {
        directory().listFiles()?.forEach { it.delete() }
        version++
    }

    fun clearImportState() {
        _import.value = ImportState.Idle
    }

    private fun fail(message: String): ImportState = ImportState.Failed(message).also { _import.value = it }

    private fun isWhisper(file: File) = runCatching { file.inputStream().use(::hasWhisperMagic) }.getOrDefault(false)

    private companion object {
        const val STORAGE_MARGIN = 200L * 1024 * 1024

        /** Whisper ggml files start with the bytes "lmgg" (0x67676d6c little-endian). */
        fun hasWhisperMagic(input: InputStream): Boolean {
            val head = ByteArray(4)
            return input.read(head) == 4 && head.contentEquals(byteArrayOf(0x6c, 0x6d, 0x67, 0x67))
        }
    }
}
