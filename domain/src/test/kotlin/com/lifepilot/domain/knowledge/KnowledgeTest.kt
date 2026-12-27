package com.lifepilot.domain.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeTest {

    @Test
    fun shortTextIsOneChunkAndPagesKeepTheirNumbers() {
        assertEquals(listOf(ChunkDraft("Hello world.", null)), TextChunker.split(listOf("  Hello   world.  "), paged = false))
        val paged = TextChunker.split(listOf("Page one.", "", "Page three."), paged = true)
        assertEquals(listOf(ChunkDraft("Page one.", 1), ChunkDraft("Page three.", 3)), paged)
    }

    @Test
    fun longTextBreaksAtSentencesWithOverlapAndNoTextIsLost() {
        val sentence = "Photosynthesis turns light into chemical energy in plants. "
        val text = sentence.repeat(60) // about 3,500 characters
        val chunks = TextChunker.split(listOf(text), paged = false)
        assertTrue(chunks.size in 4..6)
        chunks.forEach { chunk ->
            assertTrue(chunk.text.length <= TextChunker.TARGET)
            assertTrue("ends mid-sentence: ${chunk.text.takeLast(20)}", chunk.text.endsWith("."))
        }
        // Each chunk starts with words from the end of the one before, so nothing falls between.
        chunks.zipWithNext().forEach { (a, b) -> assertTrue(a.text.contains(b.text.take(12))) }
        assertTrue(text.trim().startsWith(chunks.first().text.take(50)))
        assertTrue(text.trim().endsWith(chunks.last().text.takeLast(50)))
    }

    @Test
    fun paragraphsArePreferredAndBrokenLinesCleaned() {
        val para = "word ".repeat(120).trim() // 599 characters
        val chunks = TextChunker.split(listOf("$para\r\n\r\n\r\n$para"), paged = false)
        assertEquals(2, chunks.size)
        assertFalse(chunks[0].text.contains('\r'))
    }

    private fun item(id: Long, title: String, text: String, source: KnowledgeSource = KnowledgeSource.NOTE) = SearchItem(source, id, title, text)

    @Test
    fun rareWordsAndTitlesRankFirst() {
        val items = listOf(
            item(1, "Shopping", "Buy milk and bread and eggs for the week"),
            item(2, "Python study", "Learn loops and functions"),
            item(3, "Ideas", "Maybe try python later, also milk tea, also a long list of other things to do some day"),
        )
        val hits = KeywordSearch.search("python", items)
        assertEquals(listOf(2L, 3L), hits.map { it.item.itemId })
        assertEquals(1L, KeywordSearch.search("milk bread", items).first().item.itemId)
        assertTrue(KeywordSearch.search("the and of", items).isEmpty())
    }

    @Test
    fun simplePluralsAndPrefixesMatch() {
        val items = listOf(item(1, "", "Two meetings planned with the bank"), item(2, "", "Banking app password reset"))
        assertEquals(setOf(1L, 2L), KeywordSearch.search("bank", items).map { it.item.itemId }.toSet())
        assertEquals(listOf(1L), KeywordSearch.search("meeting", items).map { it.item.itemId })
        // Short words only match whole words.
        assertTrue(KeywordSearch.search("me", items).isEmpty())
    }

    @Test
    fun commonWordFormsMatchEachOther() {
        listOf(
            "rebase" to "rebasing", "rebased" to "rebase", "make" to "making", "planning" to "plan",
            "studies" to "study", "running" to "run", "passes" to "pass", "notes" to "note",
        ).forEach { (word, term) ->
            assertTrue("$term should find $word", KeywordSearch.matches(word, term))
            assertTrue("$word should find $term", KeywordSearch.matches(term, word))
        }
        assertFalse(KeywordSearch.matches("bus", "busy"))
        assertFalse(KeywordSearch.matches("pass", "pa"))
    }

    @Test
    fun sinhalaWordsKeepTheirVowelSigns() {
        assertEquals(listOf("මම", "ගෙදර", "යනවා"), KeywordSearch.tokens("මම ගෙදර යනවා."))
        val items = listOf(item(1, "", "හෙට බැංකුවට යන්න"), item(2, "", "අද ගෙදර වැඩ"))
        assertEquals(listOf(1L), KeywordSearch.search("බැංකුවට", items).map { it.item.itemId })
    }

    @Test
    fun snippetIsCentredOnTheMatch() {
        val text = "start " + "filler ".repeat(60) + "the KEYWORD is here " + "more ".repeat(60)
        val s = KeywordSearch.snippet(text, listOf("keyword"))
        assertTrue(s, s.contains("KEYWORD"))
        assertTrue(s.startsWith("…") && s.endsWith("…"))
        assertTrue(s.length <= 170)
    }

    @Test
    fun wrappedPdfLinesAreJoinedButParagraphsAndSentencesStay() {
        val pdf = "Three factors limit the rate: light, carbon dioxide\nconcentration and temperature.\nGlucose is stored.\n\nnew paragraph\n- item one\n- item two"
        assertEquals(
            "Three factors limit the rate: light, carbon dioxide concentration and temperature.\nGlucose is stored.\n\nnew paragraph\n- item one\n- item two",
            TextChunker.unwrapLines(pdf),
        )
    }

    @Test
    fun readingTextDropsTheOverlapSoNothingShowsTwice() {
        val text = (1..80).joinToString(" ") { "Sentence $it explains idea number ${it * 7} in a few words." }
        val chunks = TextChunker.split(listOf(text), paged = false).mapIndexed { i, c -> DocumentChunk(i.toLong(), 1, i, c.text, c.page) }
        val joined = TextChunker.forReading(chunks).joinToString(" ")
        assertEquals(text, joined)
    }
}
