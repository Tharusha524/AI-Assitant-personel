package com.lifepilot.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingContentTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun skipIsAvailableOnTheFirstStep() {
        var skipped = false
        compose.setContent {
            LifePilotTheme {
                OnboardingContent(UserPreferences(), onEdit = {}, onFinish = {}, onSkip = { skipped = true })
            }
        }
        compose.onNodeWithTag("onboarding_skip").performClick()
        assertTrue(skipped)
    }

    @Test
    fun walkingThroughAllStepsFinishesWithTheChosenAnswers() {
        var draft by mutableStateOf(UserPreferences())
        var finished = false
        compose.setContent {
            LifePilotTheme {
                OnboardingContent(
                    draft = draft,
                    onEdit = { draft = it(draft) },
                    onFinish = { finished = true },
                    onSkip = {},
                )
            }
        }

        compose.onNodeWithText("Welcome to LifePilot").assertExists()
        compose.onNodeWithTag("onboarding_next").performClick()

        compose.onNodeWithText("24-hour").performClick()
        compose.onNodeWithTag("onboarding_next").performClick()

        compose.onNodeWithText("Your day").assertExists()
        compose.onNodeWithTag("onboarding_next").performClick()

        compose.onNodeWithText("Start using LifePilot").assertExists()
        compose.onNodeWithTag("onboarding_next").performClick()

        assertTrue(finished)
        assertEquals(TimeFormat.TWENTY_FOUR_HOUR, draft.timeFormat)
    }
}
