package com.lifepilot.core.llm.meaning

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.lifepilot.core.llm.GgufReader
import com.lifepilot.core.llm.ImportState
import com.lifepilot.core.llm.LlamaNative
import com.lifepilot.core.llm.ModelManager
import com.lifepilot.core.llm.NotGgufException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** The model for search by meaning on this phone. */
data class MeaningModel(val fileName: String, val sizeBytes: Long)

/** Keeps one small model for search by meaning in the app's private folder (files/meaning). */
@Singleton
class MeaningModels @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val _import = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _import.asStateFlow()

    fun directory(): File = File(context.filesDir, "meaning").apply { mkdirs() }

    internal fun current(): File? = directory().listFiles()?.filter { it.isFile && it.name.endsWith(".gguf") }?.maxByOrNull { it.lastModified() }

    suspend fun installed(): MeaningModel? = withContext(Dispatchers.IO) { current()?.let { MeaningModel(it.name, it.length()) } }

    /** Copies the model the user picked and tries it; the one before is replaced only if it works. */
    suspend fun import(uri: Uri): ImportState = withContext(Dispatchers.IO) {
        val result = try {
            copyAndTry(uri)
        } catch (e: NotGgufException) {
            ImportState.Failed(e.message ?: "This is not a GGUF model file.")
        } catch (e: IOException) {
            ImportState.Failed("The model could not be copied: ${e.message ?: "storage error"}.")
        } catch (_: SecurityException) {
            ImportState.Failed("LifePilot was not allowed to read that file.")
        }
        _import.value = result
        result
    }

    private suspend fun copyAndTry(uri: Uri): ImportState {
        val resolver = context.contentResolver
        val (displayName, size) = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) (c.getString(0) ?: "meaning.gguf") to (if (c.isNull(1)) -1L else c.getLong(1)) else null
        } ?: ("meaning.gguf" to -1L)
        val header = resolver.openInputStream(uri)?.use(GgufReader::read) ?: throw IOException("The file could not be opened.")
        if (!header.isTextEmbedder) return ImportState.Failed("This is not a model for search by meaning.")
        if (size > 0 && StatFs(context.filesDir.absolutePath).availableBytes - size < STORAGE_MARGIN) {
            return ImportState.Failed("Not enough storage for this model.")
        }
        val name = ModelManager.safeName(displayName)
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
            problem(partial)?.let { return ImportState.Failed(it) }
            dir.listFiles()?.filter { it.name.endsWith(".gguf") }?.forEach { it.delete() }
            if (!partial.renameTo(File(dir, name))) throw IOException("The model could not be saved.")
        } finally {
            partial.delete()
        }
        return ImportState.Done(name)
    }

    /** Removes the model and everything made with it. */
    suspend fun delete() = withContext(Dispatchers.IO) {
        directory().listFiles()?.forEach { it.delete() }
        _import.value = ImportState.Idle
    }

    fun clearImportState() {
        _import.value = ImportState.Idle
    }

    internal companion object {
        const val STORAGE_MARGIN = 200L * 1024 * 1024
    }

    /**
     * Some files on the internet were made with the wrong word table: they load, but read every
     * word as "unknown", so all searches would find the same things. Two different words must
     * give different numbers.
     */
    private fun problem(file: File): String? {
        if (!LlamaNative.ensureLoaded(context.applicationInfo.nativeLibraryDir)) return "The AI engine does not run on this phone's processor."
        val handle = LlamaNative.embedLoad(file.absolutePath, 2)
        if (handle == 0L) return "This model could not be loaded. It may be damaged or of another kind."
        return try {
            val a = LlamaNative.embed(handle, "query: car")
            val b = LlamaNative.embed(handle, "query: music")
            when {
                a == null || b == null -> "This model does not work here."
                a.indices.all { kotlin.math.abs(a[it] - b[it]) < 1e-4f } -> "This model file is faulty: it does not tell words apart. Try another version of it."
                else -> null
            }
        } finally {
            LlamaNative.embedFree(handle)
        }
    }
}
