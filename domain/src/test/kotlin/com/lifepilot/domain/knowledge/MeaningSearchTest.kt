package com.lifepilot.domain.knowledge

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MeaningSearchTest {
    /** Texts about the same topic share a direction. */
    private class FakeEmbedder(var id: String? = "m1") : TextEmbedder {
        val read = mutableListOf<String>()
        var onRead: () -> Unit = {}
        override suspend fun modelId() = id
        override suspend fun passage(text: String): FloatArray? {
            onRead()
            read += text
            return vector(text)
        }
        override suspend fun query(text: String) = vector(text)
        private fun vector(text: String) = floatArrayOf(
            if ("car" in text || "vehicle" in text) 1f else 0f,
            if ("gym" in text || "exercise" in text) 1f else 0f,
            if ("Amma" in text) 1f else 0f,
        )
    }

    private class FakeStore : VectorStore {
        val saved = mutableMapOf<String, Map<String, FloatArray>>()
        var saves = 0
        override suspend fun load(modelId: String) = saved[modelId].orEmpty()
        override suspend fun save(modelId: String, vectors: Map<String, FloatArray>) { saves++; saved[modelId] = vectors }
        override suspend fun clear() = saved.clear()
    }

    private fun note(id: Long, text: String) = SearchItem(KnowledgeSource.NOTE, id, "", text)
    private val car = note(1, "Service the car")
    private val gym = note(2, "gym on Monday")
    private val amma = note(3, "Amma's birthday")

    @Test
    fun findsByMeaningWithoutSharedWords() = runBlocking {
        val index = MeaningIndex(FakeEmbedder(), FakeStore())
        index.build(listOf(car, gym, amma))
        val items = listOf(car, gym, amma)
        val hits = MeaningMerge.merge(KeywordSearch.search("vehicle", items), items, index.closeness("vehicle", items), 20)
        assertEquals(listOf(1L), hits.map { it.item.itemId })
        assertTrue(hits.single().byMeaning)
    }

    @Test
    fun onlyNewOrChangedTextsArePreparedAndDeletedOnesForgotten() = runBlocking {
        val embedder = FakeEmbedder()
        val store = FakeStore()
        MeaningIndex(embedder, store).build(listOf(car, gym))
        assertEquals(2, embedder.read.size)

        // A new start of the app, one note changed, one the same.
        embedder.read.clear()
        val index = MeaningIndex(embedder, store)
        index.build(listOf(car, note(2, "gym on Tuesday")))
        assertEquals(listOf("gym on Tuesday"), embedder.read)

        index.build(listOf(car))
        assertEquals(1, store.saved.getValue("m1").size)
        index.clear()
        assertTrue(store.saved.isEmpty())
        assertNull(index.closeness("vehicle", listOf(car)))
        assertNull(index.progress.value)
    }

    @Test
    fun noModelMeansWordsOnlyAndAnotherModelStartsFresh() = runBlocking {
        val embedder = FakeEmbedder(id = null)
        val index = MeaningIndex(embedder, FakeStore())
        index.build(listOf(car))
        assertTrue(embedder.read.isEmpty())
        assertNull(index.closeness("vehicle", listOf(car)))

        embedder.id = "m1"
        index.build(listOf(car))
        embedder.id = "m2"
        assertNull(index.closeness("vehicle", listOf(car)))
        index.build(listOf(car))
        assertEquals(2, embedder.read.size)
    }

    @Test
    fun leavingTheScreenKeepsWhatWasMade() = runBlocking {
        val embedder = FakeEmbedder()
        val store = FakeStore()
        embedder.onRead = { if (embedder.read.size == 1) throw CancellationException("left") }
        val index = MeaningIndex(embedder, store)
        try {
            index.build(listOf(car, gym))
            fail("not cancelled")
        } catch (_: CancellationException) {
        }
        assertEquals(1, store.saved.getValue("m1").size)
        assertNull(index.progress.value)
    }

    @Test
    fun weakAndFarBehindMatchesAreLeftOut() {
        assertEquals(emptyList<Int>(), MeaningMerge.related(listOf(0.02, 0.04, null)))
        assertEquals(listOf(2, 0), MeaningMerge.related(listOf(0.090, 0.050, 0.100, null)))
        assertEquals(3, MeaningMerge.related(List(8) { 0.1 }).size)
        assertEquals(emptyList<Int>(), MeaningMerge.related(emptyList()))
        assertEquals(emptyList<Int>(), MeaningMerge.related(listOf(null, null)))
    }

    @Test
    fun wordResultsStayAndAgreementComesFirst() {
        val items = listOf(car, gym, amma)
        val words = listOf(SearchHit(gym, 5.0, "gym"), SearchHit(car, 4.0, "car"))
        assertEquals(words, MeaningMerge.merge(words, items, null, 20))
        val both = MeaningMerge.merge(words, items, listOf(0.1, 0.0, 0.09), 20)
        assertEquals(listOf(1L, 2L, 3L), both.map { it.item.itemId })
        assertEquals(listOf(false, false, true), both.map { it.byMeaning })
    }
}
