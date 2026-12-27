package com.lifepilot.feature.study

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.agent.knowledge.Flashcard
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.KnowledgeHelper
import com.lifepilot.agent.knowledge.QuizQuestion
import com.lifepilot.agent.knowledge.RevisionPlanner
import com.lifepilot.agent.knowledge.RevisionSession
import com.lifepilot.agent.knowledge.StudyOutcome
import com.lifepilot.agent.knowledge.StudySource
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.knowledge.Document
import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.feature.study.navigation.StudyRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

enum class StudyTool { QUIZ, FLASHCARDS, PLAN }

/** What the study screen shows below the source picker. */
sealed interface StudyWork {
    data object Idle : StudyWork
    data class Working(val tool: StudyTool, val ready: Int, val total: Int) : StudyWork
    data class Quiz(val questions: List<QuizQuestion>, val index: Int = 0, val chosen: Int? = null, val score: Int = 0, val finished: Boolean = false) : StudyWork
    data class Cards(val cards: List<Flashcard>, val index: Int = 0, val flipped: Boolean = false, val savedNote: Boolean = false) : StudyWork
    data class Plan(val sessions: List<RevisionSession>, val subject: String, val added: Int? = null) : StudyWork
    data class Failed(val tool: StudyTool, val error: HelperError) : StudyWork
}

data class StudyUiState(
    val documents: List<Document> = emptyList(),
    /** The chosen document, or null to study a typed topic. */
    val documentId: Long? = null,
    val topic: String = "",
    val today: LocalDate = LocalDate.now(),
    val work: StudyWork = StudyWork.Idle,
    /** Whether the current result came from a document (true) or from the model's own knowledge. */
    val fromDocument: Boolean = false,
    val complete: Boolean = true,
    val engine: EngineState = EngineState.Idle,
) {
    val canStart: Boolean get() = work !is StudyWork.Working && (documentId != null || topic.isNotBlank())
    val subject: String get() = documents.firstOrNull { it.id == documentId }?.title ?: topic.trim()
}

@HiltViewModel
class StudyViewModel @Inject constructor(
    private val helper: KnowledgeHelper,
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    private val time: TimeSource,
    documents: DocumentRepository,
    model: LanguageModel,
    saved: SavedStateHandle,
) : ViewModel() {
    private val form = MutableStateFlow(
        StudyUiState(documentId = saved.toRoute<StudyRoute>().documentId.takeIf { it > 0 }, today = today()),
    )
    private var job: Job? = null

    val state: StateFlow<StudyUiState> = combine(form, documents.observeDocuments(), model.state) { f, docs, engine ->
        // A deleted document falls back to typing a topic.
        f.copy(documents = docs, documentId = f.documentId?.takeIf { id -> docs.any { it.id == id } }, engine = engine)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), form.value)

    fun setTopic(text: String) = form.update { it.copy(topic = text.take(MAX_TOPIC)) }

    fun chooseDocument(id: Long?) = form.update { it.copy(documentId = id) }

    fun startQuiz() = start(StudyTool.QUIZ, KnowledgeHelper.QUIZ_SIZE) { source ->
        when (val r = helper.quiz(source) { n -> progress(StudyTool.QUIZ, n, KnowledgeHelper.QUIZ_SIZE) }) {
            is StudyOutcome.Success -> done(StudyWork.Quiz(r.value), r.fromDocument, r.complete)
            is StudyOutcome.Failure -> fail(StudyTool.QUIZ, r.error)
        }
    }

    fun startFlashcards() = start(StudyTool.FLASHCARDS, KnowledgeHelper.CARD_COUNT) { source ->
        when (val r = helper.flashcards(source) { n -> progress(StudyTool.FLASHCARDS, n, KnowledgeHelper.CARD_COUNT) }) {
            is StudyOutcome.Success -> done(StudyWork.Cards(r.value), r.fromDocument, r.complete)
            is StudyOutcome.Failure -> fail(StudyTool.FLASHCARDS, r.error)
        }
    }

    /** Topics from the model, dates from [RevisionPlanner]; nothing is added until the user taps Add. */
    fun startPlan(exam: LocalDate) {
        val today = today()
        if (RevisionPlanner.studyDays(today, exam) < 1) return
        val count = RevisionPlanner.topicCount(today, exam)
        val subject = state.value.subject
        start(StudyTool.PLAN, count) { source ->
            when (val r = helper.revisionTopics(source, count)) {
                is StudyOutcome.Success -> done(StudyWork.Plan(RevisionPlanner.plan(r.value, today, exam), subject), r.fromDocument, r.complete)
                is StudyOutcome.Failure -> fail(StudyTool.PLAN, r.error)
            }
        }
    }

    fun stop() = helper.stop()

    fun close() {
        if (state.value.work is StudyWork.Working) return
        form.update { it.copy(work = StudyWork.Idle) }
    }

    fun answer(option: Int) = updateWork<StudyWork.Quiz> { q ->
        if (q.chosen != null || q.finished) q
        else q.copy(chosen = option, score = q.score + if (option == q.questions[q.index].answer) 1 else 0)
    }

    fun nextQuestion() = updateWork<StudyWork.Quiz> { q ->
        when {
            q.chosen == null -> q
            q.index == q.questions.lastIndex -> q.copy(finished = true)
            else -> q.copy(index = q.index + 1, chosen = null)
        }
    }

    fun flip() = updateWork<StudyWork.Cards> { it.copy(flipped = !it.flipped) }

    fun moveCard(step: Int) = updateWork<StudyWork.Cards> { c ->
        c.copy(index = (c.index + step).coerceIn(0, c.cards.lastIndex), flipped = false)
    }

    fun saveCardsAsNote(title: String) {
        val cards = state.value.work as? StudyWork.Cards ?: return
        if (cards.savedNote) return
        viewModelScope.launch {
            val body = cards.cards.joinToString("\n\n") { "${it.front}\n${it.back}" }.take(NoteDraft.MAX_BODY)
            notes.create(NoteDraft(title = title.take(TaskDraft.MAX_TITLE), body = body))
            updateWork<StudyWork.Cards> { it.copy(savedNote = true) }
        }
    }

    /** Adds one task per study day, with the day as its due date. */
    fun addPlanTasks(titleOf: (RevisionSession) -> String) {
        val plan = state.value.work as? StudyWork.Plan ?: return
        if (plan.added != null) return
        updateWork<StudyWork.Plan> { it.copy(added = 0) } // blocks a second tap while saving
        viewModelScope.launch {
            plan.sessions.forEach { s ->
                tasks.create(TaskDraft(title = titleOf(s).take(TaskDraft.MAX_TITLE), dueDate = s.date, estimatedMinutes = SESSION_MINUTES, tags = listOf(STUDY_TAG)))
            }
            updateWork<StudyWork.Plan> { it.copy(added = plan.sessions.size) }
        }
    }

    private fun start(tool: StudyTool, total: Int, block: suspend (StudySource) -> Unit) {
        val current = state.value
        if (!current.canStart || job?.isActive == true) return
        val source = current.documentId?.let { StudySource.Document(it) } ?: StudySource.Topic(current.topic.trim())
        form.update { it.copy(work = StudyWork.Working(tool, 0, total)) }
        job = viewModelScope.launch {
            block(source)
            // A stop while the model was still loading ends without a result.
            form.update { if (it.work is StudyWork.Working) it.copy(work = StudyWork.Failed(tool, HelperError.CANCELLED)) else it }
        }
    }

    private fun progress(tool: StudyTool, ready: Int, total: Int) =
        form.update { if (it.work is StudyWork.Working) it.copy(work = StudyWork.Working(tool, ready.coerceAtMost(total), total)) else it }

    private fun done(work: StudyWork, fromDocument: Boolean, complete: Boolean) =
        form.update { it.copy(work = work, fromDocument = fromDocument, complete = complete) }

    private fun fail(tool: StudyTool, error: HelperError) = form.update { it.copy(work = StudyWork.Failed(tool, error)) }

    private inline fun <reified T : StudyWork> updateWork(crossinline change: (T) -> StudyWork) =
        form.update { f -> (f.work as? T)?.let { f.copy(work = change(it)) } ?: f }

    private fun today(): LocalDate = time.now().atZone(time.zone()).toLocalDate()

    private companion object {
        const val MAX_TOPIC = 200
        const val SESSION_MINUTES = 45
        const val STUDY_TAG = "study"
    }
}
