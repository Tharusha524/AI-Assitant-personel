package com.lifepilot.feature.documents

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.knowledge.Document
import com.lifepilot.domain.knowledge.DocumentChunk
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.knowledge.SearchHit
import com.lifepilot.domain.knowledge.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class DocumentsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val doc = Document(4, "Biology notes", DocumentKind.PDF, 2_048, 2, 3_000, 3, Instant.parse("2026-12-27T10:00:00Z"))

    private fun showList(
        documents: List<Document>?,
        query: String = "",
        results: SearchState? = null,
        onQuery: (String) -> Unit = {},
        onImport: () -> Unit = {},
        onOpenHit: (SearchHit) -> Unit = {},
        onOpenDocument: (Long) -> Unit = {},
    ) = compose.setContent {
        LifePilotTheme {
            DocumentsContent(documents, query, results, false, SnackbarHostState(), {}, onQuery, onImport, onOpenHit, onOpenDocument)
        }
    }

    @Test
    fun emptyListOffersImportAndShowsDocuments() {
        var imported = 0
        showList(emptyList(), onImport = { imported++ })
        compose.onNodeWithTag("documents_empty").assertExists()
        compose.onNodeWithTag("documents_import").performClick()
        assertEquals(1, imported)
    }

    @Test
    fun listShowsTitleAndInfoAndOpens() {
        var opened = -1L
        showList(listOf(doc), onOpenDocument = { opened = it })
        compose.onNodeWithText("Biology notes").assertIsDisplayed()
        compose.onNodeWithTag("document_4").assertTextContains("PDF", substring = true)
        compose.onNodeWithTag("document_4").assertTextContains("2 pages", substring = true)
        compose.onNodeWithTag("document_4").performClick()
        assertEquals(4L, opened)
    }

    @Test
    fun typingSearchesAndHitsOpen() {
        var typed = ""
        var hit: SearchHit? = null
        val docHit = SearchHit(SearchItem(KnowledgeSource.DOCUMENT, 4, "Biology notes", "cells", 2, 2), 3.0, "…the cell makes energy…")
        val noteHit = SearchHit(SearchItem(KnowledgeSource.NOTE, 9, "", "cells", null, null), 1.0, "cell notes", byMeaning = true)
        showList(listOf(doc), query = "cell", results = SearchState("cell", listOf(docHit, noteHit)), onQuery = { typed = it }, onOpenHit = { hit = it })

        compose.onNodeWithTag("documents_import").assertDoesNotExist()
        compose.onNodeWithTag("documents_search").performTextReplacement("cells")
        assertEquals("cells", typed)
        compose.onNodeWithTag("hit_document_4_2").assertTextContains("Page 2", substring = true)
        compose.onNodeWithText("…the cell makes energy…").assertIsDisplayed()
        compose.onNodeWithTag("hit_note_9_0").performClick()
        assertEquals(noteHit, hit)
    }

    @Test
    fun noResultsSaysSo() {
        showList(listOf(doc), query = "volcano", results = SearchState("volcano", emptyList()))
        compose.onNodeWithTag("documents_no_results").assertTextContains("volcano", substring = true)
    }

    @Test
    fun detailShowsPagesFocusesHitAndRenamesAndDeletes() {
        val chunks = listOf(
            DocumentChunk(10, 4, 0, "Cells are small.", 1),
            DocumentChunk(11, 4, 1, "Leaves are green.", 1),
            DocumentChunk(12, 4, 2, "Roots drink water.", 2),
        )
        var renamed = ""
        var deleted = 0
        compose.setContent {
            LifePilotTheme {
                DocumentDetailContent(
                    DocumentDetailState(doc, chunks.map { ReadingPart(it, it.text) }, focusChunk = 2),
                    onBack = {}, onRename = { renamed = it }, onDelete = { deleted++ },
                )
            }
        }
        compose.onNodeWithTag("chunk_2").assertIsDisplayed()
        compose.onNodeWithText("Page 2").assertExists()

        compose.onNodeWithTag("document_rename").performClick()
        compose.onNodeWithTag("document_name").performTextReplacement("Plants")
        compose.onNodeWithTag("document_name_save").performClick()
        assertEquals("Plants", renamed)

        compose.onNodeWithTag("document_delete").performClick()
        compose.onNodeWithTag("document_delete_confirm").performClick()
        assertEquals(1, deleted)
    }
}
