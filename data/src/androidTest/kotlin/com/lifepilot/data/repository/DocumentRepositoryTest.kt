package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.DocumentLimits
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.DocumentReadException
import com.lifepilot.domain.knowledge.ExtractedDocument
import com.lifepilot.domain.knowledge.KnowledgeSearch
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.knowledge.TextChunker
import com.lifepilot.domain.model.NoteDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId

/** Documents saved in the real database, and search across notes, memory and documents. */
@RunWith(AndroidJUnit4::class)
class DocumentRepositoryTest {
    private val clock = object : TimeSource {
        override fun now(): Instant = Instant.parse("2026-12-27T10:00:00Z")
        override fun zone(): ZoneId = ZoneId.of("Asia/Colombo")
    }
    private lateinit var db: LifePilotDatabase
    private lateinit var documents: DefaultDocumentRepository
    private lateinit var notes: DefaultNoteRepository
    private lateinit var memories: DefaultMemoryRepository
    private lateinit var search: KnowledgeSearch

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java).build()
        documents = DefaultDocumentRepository(db.documentDao(), clock)
        notes = DefaultNoteRepository(db.noteDao(), clock)
        memories = DefaultMemoryRepository(db.memoryDao(), clock)
        search = KnowledgeSearch(notes, memories, documents)
    }

    @After
    fun tearDown() = db.close()

    private fun sentences(n: Int, topic: String) = (1..n).joinToString(" ") { "Sentence $it talks about $topic number $it in detail." }

    @Test
    fun addKeepsPagesChunksAndReadsBackInOrder() = runTest {
        val pages = listOf(sentences(40, "photosynthesis"), sentences(40, "mitochondria"))
        val id = documents.add(ExtractedDocument("  Biology   notes ", DocumentKind.PDF, 2048, pages, isPaged = true))

        val doc = documents.observeDocument(id).first()!!
        assertEquals("Biology notes", doc.title)
        assertEquals(DocumentKind.PDF, doc.kind)
        assertEquals(2, doc.pageCount)
        assertEquals(clock.now(), doc.addedAt)

        val chunks = documents.chunks(id)
        assertEquals(doc.chunkCount, chunks.size)
        assertTrue(chunks.size >= 4)
        assertEquals(chunks.indices.toList(), chunks.map { it.index })
        assertEquals(setOf(1, 2), chunks.mapNotNull { it.page }.toSet())
        // Reading text without the overlap still holds every sentence once.
        val reading = TextChunker.forReading(chunks).joinToString(" ")
        assertTrue(reading.contains("Sentence 40 talks about mitochondria"))
        assertEquals(1, Regex("Sentence 17 talks about photosynthesis").findAll(reading).count())
    }

    @Test
    fun renameAndDeleteAlsoRemoveChunks() = runTest {
        val id = documents.add(ExtractedDocument("a.txt", DocumentKind.TEXT, 10, listOf(sentences(5, "rivers")), isPaged = false))
        documents.rename(id, "Rivers")
        assertEquals("Rivers", documents.observeDocument(id).first()!!.title)
        assertNull(documents.observeDocument(id).first()!!.pageCount)

        documents.delete(id)
        assertNull(documents.observeDocument(id).first())
        assertTrue(documents.chunks(id).isEmpty())
        assertTrue(documents.allChunks().isEmpty())
    }

    @Test
    fun refusesEmptyAndTooLargeText() = runTest {
        try {
            documents.add(ExtractedDocument("blank.pdf", DocumentKind.PDF, 10, listOf("   ", "\n"), isPaged = true))
            fail("blank document was saved")
        } catch (e: DocumentReadException) {
            assertEquals(DocumentReadError.NO_TEXT, e.error)
        }
        try {
            documents.add(ExtractedDocument("big.txt", DocumentKind.TEXT, 10, listOf("a".repeat(DocumentLimits.MAX_CHARS + 1)), isPaged = false))
            fail("too large document was saved")
        } catch (e: DocumentReadException) {
            assertEquals(DocumentReadError.TOO_LARGE, e.error)
        }
        assertTrue(documents.observeDocuments().first().isEmpty())
    }

    @Test
    fun searchFindsNotesMemoryAndDocumentPages() = runTest {
        val noteId = notes.create(NoteDraft(title = "Trip plan", body = "Book the train to Kandy on Friday."))
        val memoryId = memories.add("My sister lives in Kandy.")
        val docId = documents.add(
            ExtractedDocument("Guide", DocumentKind.PDF, 100, listOf(sentences(10, "beaches"), "The temple in Kandy opens at 5 am."), isPaged = true),
        )

        val hits = search.search("kandy")
        assertEquals(setOf(KnowledgeSource.NOTE, KnowledgeSource.MEMORY, KnowledgeSource.DOCUMENT), hits.map { it.item.source }.toSet())
        assertEquals(noteId, hits.first { it.item.source == KnowledgeSource.NOTE }.item.itemId)
        assertEquals(memoryId, hits.first { it.item.source == KnowledgeSource.MEMORY }.item.itemId)
        val docHit = hits.first { it.item.source == KnowledgeSource.DOCUMENT }
        assertEquals(docId, docHit.item.itemId)
        assertEquals(2, docHit.item.page)

        assertEquals(listOf(KnowledgeSource.NOTE), search.search("kandy", setOf(KnowledgeSource.NOTE)).map { it.item.source })
        assertTrue(search.searchDocument(docId, "temple", 5).all { it.item.itemId == docId && it.item.page == 2 })
        assertTrue(search.search("volcano").isEmpty())
    }
}
