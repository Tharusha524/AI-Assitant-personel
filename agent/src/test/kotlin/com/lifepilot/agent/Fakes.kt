package com.lifepilot.agent

import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.ai.AiSettings
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.FinishReason
import com.lifepilot.domain.ai.GenerationRequest
import com.lifepilot.domain.ai.GenerationResult
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.Memory
import com.lifepilot.domain.ai.MemoryRepository
import com.lifepilot.domain.ai.ReplyLanguage
import com.lifepilot.domain.model.Category
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.HabitDraft
import com.lifepilot.domain.model.HabitSchedule
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.Tag
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.repository.CompletionResult
import com.lifepilot.domain.repository.DueChange
import com.lifepilot.domain.repository.FocusTimer
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Saturday 26 December 2026, 10:00 in Colombo. */
class FixedTime : TimeSource {
    var instant: Instant = Instant.parse("2026-12-26T04:30:00Z")
    override fun now(): Instant = instant
    override fun zone(): ZoneId = ZoneId.of("Asia/Colombo")
}

class FakeTasks : TaskRepository {
    val tasks = MutableStateFlow<List<Task>>(emptyList())
    private var nextId = 1L

    override fun observeTasks(): Flow<List<Task>> = tasks
    override fun observeTask(id: Long): Flow<Task?> = tasks.map { all -> all.firstOrNull { it.id == id } }
    override fun observeCategories(): Flow<List<Category>> = MutableStateFlow(emptyList())
    override fun observeTags(): Flow<List<Tag>> = MutableStateFlow(emptyList())

    override suspend fun create(draft: TaskDraft): Long {
        val id = nextId++
        val now = Instant.EPOCH
        tasks.value = tasks.value + Task(
            id = id, title = draft.title, description = draft.description, category = null, priority = draft.priority,
            status = TaskStatus.NOT_STARTED, createdAt = now, updatedAt = now, dueDate = draft.dueDate, dueTime = draft.dueTime,
            estimatedMinutes = null, completedAt = null, reminderMinutesBefore = draft.reminderMinutesBefore, recurrence = null,
            postponedCount = 0, subtasks = emptyList(), tags = emptyList(),
        )
        return id
    }

    override suspend fun update(id: Long, draft: TaskDraft) = Unit
    override suspend fun delete(id: Long) { tasks.value = tasks.value.filterNot { it.id == id } }
    override suspend fun duplicate(id: Long): Long? = null
    override suspend fun setStatus(id: Long, status: TaskStatus) = Unit
    override suspend fun complete(id: Long): CompletionResult {
        tasks.value = tasks.value.map { if (it.id == id) it.copy(status = TaskStatus.COMPLETED) else it }
        return CompletionResult(id, null)
    }
    override suspend fun undoComplete(result: CompletionResult) = Unit
    override suspend fun reopen(id: Long) = Unit
    override suspend fun setSubtaskDone(subtaskId: Long, done: Boolean) = Unit
    override suspend fun createCategory(name: String, colorArgb: Int?): Long = 0
    override suspend fun deleteCategory(id: Long) = Unit
    override suspend fun snooze(id: Long, until: Instant) = Unit
    override suspend fun markReminderShown(id: Long, at: Instant) = Unit
    override suspend fun applyDueChanges(changes: List<DueChange>): List<DueChange> = emptyList()
}

class FakeNotes : NoteRepository {
    val notes = MutableStateFlow<List<Note>>(emptyList())
    override fun observeNotes(): Flow<List<Note>> = notes
    override fun observeNote(id: Long): Flow<Note?> = notes.map { all -> all.firstOrNull { it.id == id } }
    override suspend fun create(draft: NoteDraft): Long {
        val id = notes.value.size + 1L
        notes.value = notes.value + Note(id, draft.title, draft.body, null, null, null, false, Instant.EPOCH, Instant.EPOCH)
        return id
    }
    override suspend fun update(id: Long, draft: NoteDraft) = Unit
    override suspend fun setPinned(id: Long, pinned: Boolean) = Unit
    override suspend fun delete(id: Long) = Unit
}

class FakeHabits : HabitRepository {
    val habits = MutableStateFlow(
        listOf(Habit(1, "Drink water", HabitSchedule(), null, null, Instant.EPOCH, false, emptySet())),
    )
    override fun observeHabits(): Flow<List<Habit>> = habits
    override fun observeHabit(id: Long): Flow<Habit?> = habits.map { all -> all.firstOrNull { it.id == id } }
    override suspend fun create(draft: HabitDraft): Long = 0
    override suspend fun update(id: Long, draft: HabitDraft) = Unit
    override suspend fun setArchived(id: Long, archived: Boolean) = Unit
    override suspend fun delete(id: Long) = Unit
    override suspend fun setDone(id: Long, date: LocalDate, done: Boolean) {
        habits.value = habits.value.map { if (it.id == id) it.copy(checks = if (done) it.checks + date else it.checks - date) else it }
    }
    override suspend fun markReminderShown(id: Long, at: Instant) = Unit
}

class FakeFocus : FocusTimer {
    var started: Int? = null
    override suspend fun start(kind: FocusKind, minutes: Int, taskId: Long?) { started = minutes }
    override suspend fun stop() = Unit
    override suspend fun refresh() = Unit
}

class FakeMemories : MemoryRepository {
    val memories = MutableStateFlow<List<Memory>>(emptyList())
    override fun observeMemories(): Flow<List<Memory>> = memories
    override suspend fun add(text: String): Long {
        val id = memories.value.size + 1L
        memories.value = memories.value + Memory(id, text, Instant.EPOCH, Instant.EPOCH)
        return id
    }
    override suspend fun update(id: Long, text: String) = Unit
    override suspend fun delete(id: Long) { memories.value = memories.value.filterNot { it.id == id } }
    override suspend fun deleteAll() { memories.value = emptyList() }
}

class FakeSettings(model: String? = "test.gguf") : AiSettingsRepository {
    override val settings = MutableStateFlow(AiSettings(activeModelFile = model))
    override suspend fun setActiveModel(fileName: String?) = Unit
    override suspend fun setContextSize(tokens: Int) = Unit
    override suspend fun setThreads(threads: Int) = Unit
    override suspend fun setUnloadAfterMinutes(minutes: Int) = Unit
    override suspend fun setBatterySaver(enabled: Boolean) = Unit
    override suspend fun setReplyLanguage(language: ReplyLanguage) = Unit
    override suspend fun setOnlineLookup(enabled: Boolean) { settings.value = settings.value.copy(onlineLookup = enabled) }
}

/** Answers with a fixed text, streamed in small pieces like the real engine. */
class FakeModel(var answer: String = "") : LanguageModel {
    val requests = mutableListOf<GenerationRequest>()
    override val state: StateFlow<EngineState> = MutableStateFlow(EngineState.Idle)
    override suspend fun generate(request: GenerationRequest, onText: (String) -> Unit): GenerationResult {
        requests += request
        answer.chunked(3).forEach(onText)
        return GenerationResult(answer, FinishReason.STOP, 100, answer.length / 3, 0, 5)
    }
    override fun cancel() = Unit
    override suspend fun unload() = Unit
}

class FakeDocuments : com.lifepilot.domain.knowledge.DocumentRepository {
    val docs = MutableStateFlow<List<com.lifepilot.domain.knowledge.Document>>(emptyList())
    private val chunkMap = mutableMapOf<Long, List<com.lifepilot.domain.knowledge.DocumentChunk>>()

    /** Adds a document split by the real chunker, as the app would. */
    fun put(title: String, pages: List<String>, paged: Boolean = true): Long {
        val id = docs.value.size + 1L
        val drafts = com.lifepilot.domain.knowledge.TextChunker.split(pages, paged)
        chunkMap[id] = drafts.mapIndexed { i, c -> com.lifepilot.domain.knowledge.DocumentChunk(id * 1000 + i, id, i, c.text, c.page) }
        docs.value = docs.value + com.lifepilot.domain.knowledge.Document(
            id, title, com.lifepilot.domain.knowledge.DocumentKind.PDF, 100, pages.size, pages.sumOf { it.length }, drafts.size, Instant.EPOCH,
        )
        return id
    }

    override fun observeDocuments(): Flow<List<com.lifepilot.domain.knowledge.Document>> = docs
    override fun observeDocument(id: Long): Flow<com.lifepilot.domain.knowledge.Document?> = docs.map { all -> all.firstOrNull { it.id == id } }
    override suspend fun chunks(documentId: Long) = chunkMap[documentId].orEmpty()
    override suspend fun allChunks() = chunkMap.values.flatten()
    override suspend fun add(document: com.lifepilot.domain.knowledge.ExtractedDocument): Long = put(document.title, document.pages, document.isPaged)
    override suspend fun rename(id: Long, title: String) = Unit
    override suspend fun delete(id: Long) { docs.value = docs.value.filterNot { it.id == id }; chunkMap.remove(id) }
}

fun helperFor(
    model: LanguageModel,
    settings: AiSettingsRepository = FakeSettings(),
    notes: NoteRepository = FakeNotes(),
    memories: MemoryRepository = FakeMemories(),
    documents: FakeDocuments = FakeDocuments(),
) = com.lifepilot.agent.knowledge.KnowledgeHelper(
    model,
    settings,
    com.lifepilot.agent.knowledge.SourcePicker(com.lifepilot.domain.knowledge.KnowledgeSearch(notes, memories, documents), documents),
)

/** Answers like Wikipedia would and remembers what was asked. */
class FakeOnline(var result: com.lifepilot.domain.web.LookupResult = com.lifepilot.domain.web.LookupResult.NothingFound) : com.lifepilot.domain.web.OnlineLookup {
    val asked = mutableListOf<String>()
    override suspend fun find(query: String, sinhala: Boolean): com.lifepilot.domain.web.LookupResult {
        asked += query
        return result
    }
}
