package com.lifepilot.feature.assistant

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.StoredMessage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class MessageBubbleTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(text: String, label: String? = null) = compose.setContent {
        LifePilotTheme { MessageBubble(StoredMessage(1, 1, ChatRole.ASSISTANT, text, Instant.EPOCH, label)) }
    }

    @Test
    fun codeBlocksAndInlineCodeLoseTheirMarks() {
        show("Use `git reset --soft HEAD~1` like this:\n```bash\n    git reset --soft HEAD~1\n```\nDone.")
        compose.onNodeWithTag("chat_code").assertTextEquals("git reset --soft HEAD~1")
        compose.onNodeWithText("Use git reset --soft HEAD~1 like this:").assertExists()
        compose.onNodeWithText("Done.").assertExists()
    }

    @Test
    fun dangerLabelShowsAsWarningAndSourcesAsSources() {
        show("Run it.", "⚠ Careful: git reset --hard can delete your work.")
        compose.onNodeWithTag("chat_warning").assertTextEquals("Careful: git reset --hard can delete your work.")
    }

    @Test
    fun sourcesLabelIsShown() {
        show("Oxygen [1].", "From: Biology (p. 1, 3)")
        compose.onNodeWithTag("chat_sources").assertTextEquals("From: Biology (p. 1, 3)")
    }
}
