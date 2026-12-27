package com.lifepilot.feature.documents

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.KnowledgeHelper
import com.lifepilot.agent.knowledge.SourceRef
import com.lifepilot.agent.knowledge.TextEvent
import com.lifepilot.agent.knowledge.TextTask
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.knowledge.DocumentRepository
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.feature.documents.navigation.DocumentAiRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DocumentTool { SUMMARY, NOTES, ASK }

/** One result: a summary, study notes, or the answer to [question]. */
data class AiAnswer(
    val question: String? = null,
    val text: String = "",
    val sources: List<SourceRef> = emptyList(),
    /** False when only parts of a long document fitted. */
    val complete: Boolean = true,
    val error: HelperError? = null,
    val running: Boolean = true,
    val savedNoteId: Long? = null,
)

data class DocumentAiState(
    val tool: DocumentTool,
    val title: String? = null,
    val answers: List<AiAnswer> = emptyList(),
    val engine: EngineState = EngineState.Idle,
) {
    val running: Boolean get() = answers.any { it.running }
}

@HiltViewModel
class DocumentAiViewModel @Inject constructor(
    private val helper: KnowledgeHelper,
    private val notes: NoteRepository,
    documents: DocumentRepository,
    model: LanguageModel,
    saved: SavedStateHandle,
) : ViewModel() {
    private val route = saved.toRoute<DocumentAiRoute>()
    val tool: DocumentTool = DocumentTool.entries.firstOrNull { it.name == route.tool } ?: DocumentTool.SUMMARY
    val documentId: Long = route.documentId
    private val answers = MutableStateFlow<List<AiAnswer>>(emptyList())
    private var job: Job? = null

    val state: StateFlow<DocumentAiState> = combine(documents.observeDocument(documentId).map { it?.title }, answers, model.state) { title, list, engine ->
        DocumentAiState(tool, title, list, engine)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocumentAiState(tool))

    init {
        if (tool != DocumentTool.ASK) run(null)
    }

    fun ask(question: String) {
        val q = question.trim()
        if (q.isNotEmpty()) run(q)
    }

    /** Runs the last job again, after an error or a stop. */
    fun retry() {
        val last = answers.value.lastOrNull() ?: return
        if (last.running) return
        answers.update { it.dropLast(1) }
        run(last.question)
    }

    fun stop() = helper.stop()

    fun saveAsNote(index: Int, title: String) {
        val answer = answers.value.getOrNull(index) ?: return
        if (answer.running || answer.text.isBlank() || answer.savedNoteId != null) return
        viewModelScope.launch {
            val body = listOfNotNull(answer.question, answer.text).joinToString("\n\n").take(NoteDraft.MAX_BODY)
            val id = notes.create(NoteDraft(title = title.take(TaskDraft.MAX_TITLE), body = body))
            answers.update { list -> list.mapIndexed { i, a -> if (i == index) a.copy(savedNoteId = id) else a } }
        }
    }

    private fun run(question: String?) {
        if (state.value.running || job?.isActive == true) return
        val task = when (tool) {
            DocumentTool.SUMMARY -> TextTask.Summary(documentId)
            DocumentTool.NOTES -> TextTask.StudyNotes(documentId)
            DocumentTool.ASK -> TextTask.Ask(question ?: return, documentId)
        }
        answers.update { it + AiAnswer(question = question) }
        job = viewModelScope.launch {
            helper.write(task).collect { event ->
                when (event) {
                    TextEvent.Reading -> Unit
                    is TextEvent.Partial -> updateLast { it.copy(text = it.text + event.text) }
                    is TextEvent.Finished -> updateLast { it.copy(text = event.text, sources = event.sources, complete = event.complete, running = false) }
                    is TextEvent.Failed -> updateLast { it.copy(text = event.partialText, error = event.error, running = false) }
                }
            }
            // A stop while still loading ends without an event; never leave a spinner behind.
            updateLast { if (it.running) it.copy(running = false, error = HelperError.CANCELLED) else it }
        }
    }

    private fun updateLast(change: (AiAnswer) -> AiAnswer) = answers.update { list ->
        if (list.isEmpty()) list else list.dropLast(1) + change(list.last())
    }
}
