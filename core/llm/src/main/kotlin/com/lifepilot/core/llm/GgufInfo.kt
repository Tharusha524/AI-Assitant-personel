package com.lifepilot.core.llm

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream

/** What the header of a GGUF file says about the model inside. */
data class GgufInfo(
    val version: Int,
    val architecture: String?,
    val name: String?,
    val sizeLabel: String?,
    val contextLength: Long?,
    val fileType: Int?,
    val tensorCount: Long,
    val hasChatTemplate: Boolean,
    val license: String?,
) {
    /** True for models that only turn text into numbers (search by meaning) and cannot chat. */
    val isTextEmbedder: Boolean get() = architecture?.contains("bert", ignoreCase = true) == true

    /** A readable quantization name such as "Q4_0", from llama.cpp's file type numbers. */
    val quantization: String? get() = fileType?.let { FILE_TYPES[it] }

    companion object {
        private val FILE_TYPES = mapOf(
            0 to "F32", 1 to "F16", 2 to "Q4_0", 3 to "Q4_1", 7 to "Q8_0", 8 to "Q5_0", 9 to "Q5_1",
            10 to "Q2_K", 11 to "Q3_K_S", 12 to "Q3_K_M", 13 to "Q3_K_L", 14 to "Q4_K_S", 15 to "Q4_K_M",
            16 to "Q5_K_S", 17 to "Q5_K_M", 18 to "Q6_K", 19 to "IQ2_XXS", 20 to "IQ2_XS", 21 to "Q2_K_S",
            22 to "IQ3_XS", 23 to "IQ3_XXS", 24 to "IQ1_S", 25 to "IQ4_NL", 26 to "IQ3_S", 27 to "IQ3_M",
            28 to "IQ2_S", 29 to "IQ2_M", 30 to "IQ4_XS", 31 to "IQ1_M", 32 to "BF16",
        )
    }
}

class NotGgufException(message: String) : Exception(message)

/**
 * Reads only the metadata at the start of a GGUF file (no weights), so a wrong or damaged file
 * is refused before it is copied or loaded. Format: https://github.com/ggml-org/ggml/blob/master/docs/gguf.md
 */
object GgufReader {
    private const val MAGIC = 0x46554747 // "GGUF" read as little-endian int
    private const val MAX_KEYS = 100_000L
    private const val MAX_STRING = 64L * 1024 * 1024

    private val wanted = setOf(
        "general.architecture", "general.name", "general.size_label", "general.file_type", "general.license",
        "tokenizer.chat_template",
    )

    fun read(input: InputStream): GgufInfo {
        val s = LittleEndian(DataInputStream(BufferedInputStream(input, 64 * 1024)))
        try {
            if (s.int() != MAGIC) throw NotGgufException("This is not a GGUF model file.")
            val version = s.int()
            if (version < 2 || version > 3) throw NotGgufException("GGUF version $version is not supported.")
            val tensors = s.long()
            val keys = s.long()
            if (tensors < 0 || keys < 0 || keys > MAX_KEYS) throw NotGgufException("The file header is damaged.")

            val values = mutableMapOf<String, Any?>()
            var contextLength: Long? = null
            for (i in 0 until keys) {
                val key = s.string()
                val type = s.int()
                val keep = key in wanted || key.endsWith(".context_length")
                // The chat template can be long; only whether it exists matters here.
                val value = s.value(type, keep && key != "tokenizer.chat_template")
                if (keep) {
                    if (key.endsWith(".context_length")) contextLength = (value as? Number)?.toLong() else values[key] = value
                }
            }
            return GgufInfo(
                version = version,
                architecture = values["general.architecture"] as? String,
                name = values["general.name"] as? String,
                sizeLabel = values["general.size_label"] as? String,
                contextLength = contextLength,
                fileType = (values["general.file_type"] as? Number)?.toInt(),
                tensorCount = tensors,
                hasChatTemplate = values.containsKey("tokenizer.chat_template"),
                license = values["general.license"] as? String,
            )
        } catch (e: EOFException) {
            throw NotGgufException("The file ends too early. It may be incomplete.")
        }
    }

    private class LittleEndian(private val d: DataInputStream) {
        fun int(): Int = Integer.reverseBytes(d.readInt())
        fun long(): Long = java.lang.Long.reverseBytes(d.readLong())

        fun string(keep: Boolean = true): String {
            val len = long()
            if (len < 0 || len > MAX_STRING) throw NotGgufException("The file header is damaged.")
            if (!keep) {
                skip(len)
                return ""
            }
            val bytes = ByteArray(len.toInt())
            d.readFully(bytes)
            return String(bytes, Charsets.UTF_8)
        }

        fun skip(n: Long) {
            var left = n
            while (left > 0) {
                val skipped = d.skipBytes(minOf(left, Int.MAX_VALUE.toLong()).toInt())
                if (skipped <= 0) {
                    d.readByte() // throws EOFException at the end
                    left--
                } else {
                    left -= skipped
                }
            }
        }

        /** Reads one value of GGUF [type]; returns it only if [keep], to save memory. */
        fun value(type: Int, keep: Boolean): Any? = when (type) {
            0 -> d.readUnsignedByte()                       // uint8
            1 -> d.readByte().toInt()                       // int8
            2 -> java.lang.Short.reverseBytes(d.readShort()).toInt() and 0xFFFF // uint16
            3 -> java.lang.Short.reverseBytes(d.readShort()).toInt()            // int16
            4 -> int().toLong() and 0xFFFFFFFFL             // uint32
            5 -> int()                                      // int32
            6 -> java.lang.Float.intBitsToFloat(int())      // float32
            7 -> d.readByte().toInt() != 0                  // bool
            8 -> string(keep)                               // string
            9 -> {                                          // array: type, count, items (never kept)
                val itemType = int()
                val count = long()
                if (count < 0) throw NotGgufException("The file header is damaged.")
                val fixed = when (itemType) {
                    0, 1, 7 -> 1L
                    2, 3 -> 2L
                    4, 5, 6 -> 4L
                    10, 11, 12 -> 8L
                    else -> -1L
                }
                if (fixed > 0) skip(fixed * count) else for (i in 0 until count) value(itemType, keep = false)
                null
            }
            10 -> long()                                    // uint64 (treated as signed; fine for sizes)
            11 -> long()                                    // int64
            12 -> java.lang.Double.longBitsToDouble(long()) // float64
            else -> throw NotGgufException("The file header is damaged.")
        }
    }
}
