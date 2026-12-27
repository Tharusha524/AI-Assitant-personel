package com.lifepilot.feature.documents

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.SourceRef
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.knowledge.KnowledgeSource
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentAiScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(
        state: DocumentAiState,
        onAsk: (String) -> Unit = {},
        onSave: (Int, String) -> Unit = { _, _ -> },
        onOpen: (SourceRef) -> Unit = {},
    ) = compose.setContent {
        LifePilotTheme { DocumentAiContent(state, {}, onAsk, {}, {}, onSave, onOpen, {}) }
    }

    @Test
    fun answerShowsCleanTextPagesAndSaves() {
        val ref = SourceRef(KnowledgeSource.DOCUMENT, 4, "Biology", page = 3, chunkIndex = 5)
        var opened: SourceRef? = null
        var saved = ""
        show(
            DocumentAiState(DocumentTool.ASK, "Biology", listOf(AiAnswer("What limits it?", "**Light** and heat [1].", listOf(ref), running = false))),
            onSave = { _, title -> saved = title },
            onOpen = { opened = it },
        )
        compose.onNodeWithTag("document_ai_text").assertTextContains("Light and heat [1].")
        compose.onNodeWithTag("document_ai_source_5").assertTextContains("Page 3").performClick()
        assertEquals(ref, opened)
        compose.onNodeWithTag("document_ai_save").performClick()
        assertEquals("What limits it?: Biology", saved)
    }

    @Test
    fun notFoundIsSaidPlainlyAndQuestionsAreSent() {
        var asked = ""
        show(
            DocumentAiState(DocumentTool.ASK, "Biology", listOf(AiAnswer("Who found it?", error = HelperError.NOT_FOUND, running = false))),
            onAsk = { asked = it },
        )
        compose.onNodeWithTag("document_ai_error").assertTextContains("couldn't find", substring = true)
        compose.onNodeWithTag("document_ai_question").performTextInput("What is ATP?")
        compose.onNodeWithTag("document_ai_send").performClick()
        assertEquals("What is ATP?", asked)
    }

    @Test
    fun partialSummarySaysSo() {
        show(DocumentAiState(DocumentTool.SUMMARY, "Book", listOf(AiAnswer(text = "- Point", complete = false, running = false))))
        compose.onNodeWithText("parts of it", substring = true).assertExists()
    }
}
