package com.lifepilot.core.llm.meaning

import com.lifepilot.domain.knowledge.VectorStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * One file next to the model, so deleting the model deletes it too. It holds no text, only a
 * fingerprint of each text and its numbers. A missing or damaged file counts as empty.
 */
class FileVectorStore internal constructor(private val file: () -> File) : VectorStore {
    @Inject constructor(models: MeaningModels) : this({ File(models.directory(), "index.bin") })

    override suspend fun load(modelId: String): Map<String, FloatArray> = withContext(Dispatchers.IO) {
        val f = file()
        if (!f.exists()) return@withContext emptyMap()
        try {
            DataInputStream(f.inputStream().buffered()).use { input ->
                if (input.readInt() != VERSION || input.readUTF() != modelId) return@use emptyMap()
                val count = input.readInt()
                val size = input.readInt()
                if (count < 0 || size !in 1..MAX_SIZE) return@use emptyMap()
                buildMap { repeat(count) { put(input.readUTF(), FloatArray(size) { input.readFloat() }) } }
            }
        } catch (_: IOException) {
            emptyMap()
        }
    }

    override suspend fun save(modelId: String, vectors: Map<String, FloatArray>): Unit = withContext(Dispatchers.IO) {
        val f = file()
        val size = vectors.values.firstOrNull()?.size
        if (size == null) {
            f.delete()
            return@withContext
        }
        val same = vectors.filterValues { it.size == size }
        val partial = File(f.path + ".part")
        try {
            DataOutputStream(partial.outputStream().buffered()).use { out ->
                out.writeInt(VERSION)
                out.writeUTF(modelId)
                out.writeInt(same.size)
                out.writeInt(size)
                same.forEach { (key, vector) ->
                    out.writeUTF(key)
                    vector.forEach(out::writeFloat)
                }
            }
            partial.renameTo(f)
        } catch (_: IOException) {
            // A full phone: search still works from memory, and the file is made again next time.
        } finally {
            partial.delete()
        }
    }

    override suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        file().delete()
    }

    private companion object {
        const val VERSION = 1
        const val MAX_SIZE = 8192
    }
}
