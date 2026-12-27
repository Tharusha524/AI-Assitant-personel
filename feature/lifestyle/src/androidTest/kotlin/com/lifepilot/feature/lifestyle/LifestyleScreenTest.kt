package com.lifepilot.feature.lifestyle

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.domain.lifestyle.ExerciseKind
import com.lifepilot.domain.lifestyle.ExerciseSession
import com.lifepilot.domain.lifestyle.LifestyleSettings
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDraft
import com.lifepilot.domain.lifestyle.SleepLog
import com.lifepilot.domain.lifestyle.WaterDrink
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class LifestyleScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 27)
    private val med = Medication(4, "Vitamin D", "1 tablet", listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), true, Instant.EPOCH, null)

    private fun state(taken: Set<Pair<Long, LocalTime>> = emptySet()) = LifestyleUiState(
        today = today,
        prefs = UserPreferences(timeFormat = TimeFormat.TWENTY_FOUR_HOUR, lifestyle = LifestyleSettings(waterGoalMl = 2000, glassMl = 250)),
        drinksToday = listOf(WaterDrink(1, today, 250, Instant.EPOCH), WaterDrink(2, today, 500, Instant.EPOCH)),
        weekExercise = listOf(ExerciseSession(9, today, ExerciseKind.WALK, 30, "Park", Instant.EPOCH)),
        sleep = listOf(SleepLog(3, today, LocalTime.of(23, 0), LocalTime.of(6, 30))),
        medications = listOf(med),
        takenToday = taken,
    )

    private fun show(state: LifestyleUiState, actions: LifestyleActions = LifestyleActions()) {
        compose.setContent { LifePilotTheme { LifestyleContent(state, onBack = {}, actions = actions) } }
    }

    @Test
    fun showsTodaysWaterWeekExerciseAndLastNight() {
        var glasses = 0
        show(state(), LifestyleActions(onAddGlass = { glasses++ }))
        compose.onNodeWithTag("lifestyle_water_total").assertTextContains("750 of 2000 ml today")
        compose.onNodeWithTag("lifestyle_add_glass").performClick()
        assertEquals(1, glasses)
        compose.onNodeWithTag("lifestyle_exercise_total").assertTextContains("30 of 150 min this week")
        compose.onNodeWithTag("lifestyle_list").performScrollToNode(hasTestTag("lifestyle_last_night"))
        compose.onNodeWithTag("lifestyle_last_night").assertTextContains("Last night: 7 h 30 min")
    }

    @Test
    fun medicineShowsDisclaimerAndTogglesADose() {
        var toggled: Pair<Long, LocalTime>? = null
        show(state(taken = setOf(4L to LocalTime.of(8, 0))), LifestyleActions(onToggleDose = { id, t -> toggled = id to t }))
        compose.onNodeWithTag("lifestyle_list").performScrollToNode(hasTestTag("lifestyle_add_medicine"))
        compose.onNodeWithText("not medical advice", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1 tablet · 1 of 2 taken today").assertIsDisplayed()
        compose.onNodeWithTag("lifestyle_dose_4_8_0").assertIsSelected()
        compose.onNodeWithTag("lifestyle_dose_4_20_0").performClick()
        assertEquals(4L to LocalTime.of(20, 0), toggled)
    }

    @Test
    fun addingAMedicineWithoutANameIsRefused() {
        var saved: MedicationDraft? = null
        show(
            state(),
            LifestyleActions(onSaveMedication = { _, draft ->
                saved = draft
                draft.normalized().validate()
            }),
        )
        compose.onNodeWithTag("lifestyle_list").performScrollToNode(hasTestTag("lifestyle_add_medicine"))
        compose.onNodeWithTag("lifestyle_add_medicine").performClick()
        compose.onNodeWithTag("medicine_save").performClick()
        compose.onNodeWithText("Enter a name").assertIsDisplayed()
        compose.onNodeWithTag("medicine_name").performTextInput("Iron")
        compose.onNodeWithTag("medicine_save").performClick()
        compose.waitForIdle()
        assertEquals("Iron", saved?.name)
        assertEquals(listOf(LocalTime.of(8, 0)), saved?.times)
    }

    @Test
    fun exerciseNeedsSensibleMinutes() {
        var logged: Triple<ExerciseKind, Int, String>? = null
        show(state(), LifestyleActions(onLogExercise = { k, m, n -> logged = Triple(k, m, n) }))
        compose.onNodeWithTag("lifestyle_log_exercise").performClick()
        compose.onNodeWithTag("exercise_minutes").performTextClearance()
        compose.onNodeWithTag("exercise_save").performClick()
        compose.onNodeWithText("Enter 1 to 600 minutes").assertIsDisplayed()
        compose.onNodeWithTag("exercise_kind_1").performClick() // Run
        compose.onNodeWithTag("exercise_minutes").performTextInput("45")
        compose.onNodeWithTag("exercise_save").performClick()
        assertEquals(Triple(ExerciseKind.RUN, 45, ""), logged)
        assertTrue(true)
    }
}
