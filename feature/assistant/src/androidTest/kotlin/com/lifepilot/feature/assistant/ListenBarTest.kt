package com.lifepilot.feature.assistant

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.voice.ListenState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListenBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun listeningShowsDoneAndCancel() {
        var done = 0
        var cancelled = 0
        compose.setContent { LifePilotTheme { ListenBar(ListenState.Listening(0.4f, 1_200), { done++ }, { cancelled++ }) } }
        compose.onNodeWithText("Listening", substring = true).assertExists()
        compose.onNodeWithTag("chat_listen_done").performClick()
        compose.onNodeWithTag("chat_listen_cancel").performClick()
        assertEquals(1, done)
        assertEquals(1, cancelled)
    }

    @Test
    fun writingDownHasNoDoneButton() {
        compose.setContent { LifePilotTheme { ListenBar(ListenState.Transcribing, {}, {}) } }
        compose.onNodeWithText("Writing down", substring = true).assertExists()
        compose.onNodeWithTag("chat_listen_done").assertDoesNotExist()
        compose.onNodeWithTag("chat_listen_cancel").assertExists()
    }
}
