package com.lifepilot.core.llm.meaning

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lifepilot.core.llm.ImportState
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.knowledge.MeaningIndex
import com.lifepilot.domain.knowledge.SearchItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Search by meaning with a real model on the phone. The model tests are skipped unless the build
 * was given a model folder (-PmeaningTestModelDir).
 */
@RunWith(AndroidJUnit4::class)
class MeaningSearchModelTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val models = MeaningModels(context)

    @After
    fun cleanUp() = runBlocking {
        models.delete()
        context.cacheDir.listFiles()?.forEach { it.delete() }
        Unit
    }

    /** The file the user would pick, outside the model folder. */
    private fun picked(): File {
        val asset = context.assets.list("").orEmpty().firstOrNull { it.endsWith(".gguf") }
        assumeTrue("No meaning model given to the test build", asset != null)
        return File(context.cacheDir, asset!!).also { f -> context.assets.open(asset).use { i -> f.outputStream().use { i.copyTo(it) } } }
    }

    private fun note(id: Long, text: String) = SearchItem(KnowledgeSource.NOTE, id, "", text)

    @Test
    fun addedModelFindsRelatedTextsInEnglishAndSinhala() = runBlocking {
        assertTrue(models.import(Uri.fromFile(picked())) is ImportState.Done)
        val items = listOf(
            note(0, "Service the car on Friday, change the oil and check the tyres"),
            note(1, "Chicken curry: fry onions, add spices, coconut milk, cook 40 minutes"),
            note(2, "University fees are due at the end of the month, pay at the bank"),
            note(3, "Fix the leaking kitchen tap, call the plumber"),
            note(4, "හෙට උදේ පන්තියට යන්න ඕන"),
        )
        val index = MeaningIndex(LlamaTextEmbedder(context, models), FileVectorStore(models))
        val start = System.nanoTime()
        index.build(items)
        val built = System.nanoTime()
        fun best(query: String) = runBlocking { index.closeness(query, items)!!.map { it!! }.let { c -> c.indices.maxBy { c[it] } } }
        assertEquals(0, best("vehicle maintenance"))
        val first = System.nanoTime()
        assertEquals(1, best("dinner recipe"))
        Log.i("MeaningTest", "build ${(built - start) / 1_000_000} ms, first search ${(first - built) / 1_000_000} ms, next ${(System.nanoTime() - first) / 1_000_000} ms")
        assertEquals(2, best("tuition payment"))
        assertEquals(3, best("water pipe repair"))
        assertEquals(4, best("class tomorrow"))
        assertEquals("Sinhala finds English", 0, best("වාහනය"))

        // After an app restart nothing is made again.
        val again = MeaningIndex(LlamaTextEmbedder(context, models), FileVectorStore(models))
        assertNotNull(again.closeness("vehicle", items))
        assertTrue(File(models.directory(), "index.bin").exists())
        models.delete()
        assertTrue("deleting the model leaves nothing", models.directory().listFiles().orEmpty().isEmpty())
    }

    @Test
    fun aFileOfAnotherKindIsRefused() = runBlocking {
        val file = File(context.cacheDir, "notes.gguf").apply { writeText("not a model") }
        assertTrue(models.import(Uri.fromFile(file)) is ImportState.Failed)
        assertTrue(models.directory().listFiles().orEmpty().isEmpty())
    }

    @Test
    fun vectorsAreReadBackAndDamageCountsAsEmpty() = runBlocking {
        val store = FileVectorStore(models)
        val vector = floatArrayOf(0.25f, -1f, 3.5f)
        store.save("m1", mapOf("a" to vector))
        assertArrayEquals(vector, store.load("m1").getValue("a"), 0f)
        assertTrue("another model", store.load("m2").isEmpty())
        val file = File(models.directory(), "index.bin")
        file.writeBytes(file.readBytes().copyOf(20))
        assertTrue("cut short", store.load("m1").isEmpty())
        store.clear()
        assertTrue(!file.exists())
    }
}
