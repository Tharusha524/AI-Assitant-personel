package com.lifepilot.core.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GgufReaderTest {

    /** Builds a GGUF header with the given key/value writers. */
    private class Header(version: Int = 3, tensors: Long = 7) {
        private val buf = ByteBuffer.allocate(64 * 1024).order(ByteOrder.LITTLE_ENDIAN)
        private val entries = mutableListOf<(ByteBuffer) -> Unit>()

        init {
            buf.putInt(0x46554747).putInt(version).putLong(tensors)
        }

        private fun ByteBuffer.str(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            putLong(b.size.toLong()).put(b)
        }

        fun string(key: String, value: String) = apply { entries += { it.str(key); it.putInt(8); it.str(value) } }
        fun u32(key: String, value: Int) = apply { entries += { it.str(key); it.putInt(4); it.putInt(value) } }
        fun stringArray(key: String, vararg values: String) = apply {
            entries += { it.str(key); it.putInt(9); it.putInt(8); it.putLong(values.size.toLong()); values.forEach { v -> it.str(v) } }
        }
        fun floatArray(key: String, count: Int) = apply {
            entries += { it.str(key); it.putInt(9); it.putInt(6); it.putLong(count.toLong()); repeat(count) { _ -> it.putFloat(1f) } }
        }

        fun bytes(cutLast: Int = 0): ByteArray {
            buf.putLong(entries.size.toLong())
            entries.forEach { it(buf) }
            val out = ByteArray(buf.position() - cutLast)
            buf.flip()
            buf.get(out)
            return out
        }
    }

    private fun read(bytes: ByteArray) = GgufReader.read(ByteArrayInputStream(bytes))

    @Test
    fun readsTheUsefulKeysAndSkipsArrays() {
        val info = read(
            Header()
                .string("general.architecture", "qwen3")
                .stringArray("tokenizer.ggml.tokens", "a", "b", "ක")
                .string("general.name", "Qwen3 0.6B")
                .floatArray("tokenizer.ggml.scores", 3)
                .string("general.size_label", "0.6B")
                .u32("general.file_type", 2)
                .u32("qwen3.context_length", 40960)
                .string("tokenizer.chat_template", "{% for m in messages %}{{ m.content }}{% endfor %}")
                .string("general.license", "apache-2.0")
                .bytes(),
        )
        assertEquals(3, info.version)
        assertEquals(7L, info.tensorCount)
        assertEquals("qwen3", info.architecture)
        assertEquals("Qwen3 0.6B", info.name)
        assertEquals("0.6B", info.sizeLabel)
        assertEquals("Q4_0", info.quantization)
        assertEquals(40960L, info.contextLength)
        assertTrue(info.hasChatTemplate)
        assertEquals("apache-2.0", info.license)
    }

    @Test
    fun missingKeysAreNull() {
        val info = read(Header(version = 2).string("general.architecture", "llama").bytes())
        assertNull(info.name)
        assertNull(info.quantization)
        assertFalse(info.hasChatTemplate)
    }

    @Test(expected = NotGgufException::class)
    fun refusesOtherFiles() {
        read("PK\u0003\u0004 not a model at all".toByteArray())
    }

    @Test(expected = NotGgufException::class)
    fun refusesUnknownVersion() {
        read(Header(version = 9).bytes())
    }

    @Test(expected = NotGgufException::class)
    fun refusesATruncatedHeader() {
        read(Header().string("general.name", "Cut off here").bytes(cutLast = 4))
    }
}
