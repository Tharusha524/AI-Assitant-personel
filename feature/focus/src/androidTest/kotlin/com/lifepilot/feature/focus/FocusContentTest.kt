package com.lifepilot.feature.focus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.FocusSession
import com.lifepilot.domain.model.FocusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class FocusContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val start = Instant.parse("2026-12-26T04:00:00Z")

    private fun state(running: FocusSession? = null, next: FocusKind = FocusKind.FOCUS) = FocusUiState(
        running = running, task = null, nextKind = next, focusMinutes = 25, breakMinutes = 5,
        openTasks = emptyList(), stats = FocusStats(0, 0, 0), taskMinutes = 0,
    )

    @Test
    fun idleShowsChosenLengthAndStarts() {
        var started = false
        val lengths = mutableListOf<Pair<FocusKind, Int>>()
        compose.setContent {
            LifePilotTheme {
                FocusContent(
                    state = state(), onBack = {}, onOpenTask = {}, onPickTask = {}, onPickKind = {},
                    onSetMinutes = { k, m -> lengths += k to m }, onStart = { started = true }, onStop = {}, onTimeUp = {},
                )
            }
        }
        compose.onNodeWithTag("focus_countdown").assertTextEquals("25:00")
        compose.onNodeWithTag("focus_len_45").performClick()
        assertEquals(listOf(FocusKind.FOCUS to 45), lengths)
        compose.onNodeWithTag("focus_start").performClick()
        assertTrue(started)
    }

    @Test
    fun runningCountsDownAndStops() {
        var stopped = false
        val session = FocusSession(1, FocusKind.FOCUS, null, start, 25, endedAt = null, completed = false)
        compose.setContent {
            LifePilotTheme {
                FocusContent(
                    state = state(running = session), onBack = {}, onOpenTask = {}, onPickTask = {}, onPickKind = {},
                    onSetMinutes = { _, _ -> }, onStart = {}, onStop = { stopped = true }, onTimeUp = {},
                    clock = { start.plusSeconds(25 * 60 - 90) },
                )
            }
        }
        compose.onNodeWithTag("focus_countdown").assertTextEquals("01:30")
        compose.onNodeWithTag("focus_stop").assertIsDisplayed().performClick()
        assertTrue(stopped)
    }

    @Test
    fun timeUpOnScreenAsksToFinish() {
        var timeUp = 0
        val session = FocusSession(1, FocusKind.BREAK, null, start, 5, endedAt = null, completed = false)
        compose.setContent {
            LifePilotTheme {
                FocusContent(
                    state = state(running = session), onBack = {}, onOpenTask = {}, onPickTask = {}, onPickKind = {},
                    onSetMinutes = { _, _ -> }, onStart = {}, onStop = {}, onTimeUp = { timeUp++ },
                    clock = { start.plusSeconds(5 * 60 + 1) },
                )
            }
        }
        compose.waitForIdle()
        assertEquals(1, timeUp)
    }
}
