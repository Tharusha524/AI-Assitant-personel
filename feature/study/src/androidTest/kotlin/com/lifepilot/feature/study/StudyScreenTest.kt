package com.lifepilot.feature.study

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.agent.knowledge.Flashcard
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.QuizQuestion
import com.lifepilot.agent.knowledge.RevisionSession
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class StudyScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 27)

    private fun show(state: StudyUiState, actions: StudyActions = StudyActions()) =
        compose.setContent { LifePilotTheme { StudyContent(state, actions) } }

    @Test
    fun toolsNeedATopicFirst() {
        show(StudyUiState(today = today))
        compose.onNodeWithTag("study_quiz").assertIsNotEnabled()
        compose.onNodeWithTag("study_use_document").assertIsNotEnabled() // no documents yet
    }

    @Test
    fun quizShowsRightAnswerAndScore() {
        var chosen = -1
        val q = QuizQuestion("Where is glucose made?", listOf("Root", "Stroma", "Wall", "Seed"), 1)
        show(
            StudyUiState(topic = "plants", today = today, work = StudyWork.Quiz(listOf(q), chosen = 0)),
            StudyActions(onAnswer = { chosen = it }),
        )
        compose.onNodeWithTag("study_feedback").assertTextContains("Stroma", substring = true)
        compose.onNodeWithTag("study_next").assertTextContains("See my score")
        compose.onNodeWithTag("study_option_2").performClick()
        assertEquals(-1, chosen) // answered already
    }

    @Test
    fun finishedQuizShowsScore() {
        val q = QuizQuestion("Q", listOf("A", "B", "C", "D"), 0)
        show(StudyUiState(topic = "x", today = today, work = StudyWork.Quiz(listOf(q, q), index = 1, chosen = 0, score = 1, finished = true)))
        compose.onNodeWithTag("study_score").assertTextContains("You got 1 of 2")
    }

    @Test
    fun cardsFlipAndMove() {
        var flipped = 0
        var moved = 0
        show(
            StudyUiState(topic = "sql", today = today, work = StudyWork.Cards(listOf(Flashcard("JOIN", "Combines tables."), Flashcard("WHERE", "Filters rows.")))),
            StudyActions(onFlip = { flipped++ }, onMoveCard = { moved += it }),
        )
        compose.onNodeWithText("JOIN").assertExists()
        compose.onNodeWithTag("study_card").performClick()
        compose.onNodeWithTag("study_next_card").performClick()
        compose.onNodeWithTag("study_prev").assertIsNotEnabled()
        assertEquals(1, flipped)
        assertEquals(1, moved)
    }

    @Test
    fun planListsDaysAndAddsTasks() {
        var titles = emptyList<String>()
        val sessions = listOf(
            RevisionSession(today, listOf("Light reactions")),
            RevisionSession(today.plusDays(1), listOf("Light reactions"), finalReview = true),
        )
        show(
            StudyUiState(topic = "Photosynthesis", today = today, work = StudyWork.Plan(sessions, "Photosynthesis")),
            StudyActions(onAddPlan = { titleOf -> titles = sessions.map(titleOf) }),
        )
        compose.onNodeWithTag("study_session_0").assertExists()
        compose.onNodeWithText("Study: Light reactions").assertExists()
        compose.onNodeWithText("Final review: Photosynthesis").assertExists()
        compose.onNodeWithTag("study_add_plan").assertTextContains("Add 2 study tasks").performClick()
        assertEquals(listOf("Study: Light reactions", "Final review: Photosynthesis"), titles)
    }

    @Test
    fun missingModelOffersSetUp() {
        var opened = 0
        show(StudyUiState(topic = "x", today = today, work = StudyWork.Failed(StudyTool.QUIZ, HelperError.NO_MODEL)), StudyActions(onOpenModels = { opened++ }))
        compose.onNodeWithText("Add a model").performClick()
        assertEquals(1, opened)
    }
}
