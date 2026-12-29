package com.lifepilot.agent

import com.lifepilot.agent.knowledge.AssistantMode
import com.lifepilot.agent.knowledge.DangerCheck
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.KnowledgeHelper
import com.lifepilot.agent.knowledge.Source
import com.lifepilot.agent.knowledge.SourceRef
import com.lifepilot.agent.knowledge.TextEvent
import com.lifepilot.agent.knowledge.TextTask
import com.lifepilot.agent.knowledge.WebAnswer
import com.lifepilot.agent.knowledge.WebQuestion
import com.lifepilot.agent.phone.PhoneAction
import com.lifepilot.agent.time.WhenParser
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.ai.ChatMessage
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.FinishReason
import com.lifepilot.domain.ai.GenerationRequest
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.Memory
import com.lifepilot.domain.ai.MemoryRepository
import com.lifepilot.domain.ai.ModelUnavailableException
import com.lifepilot.domain.ai.ReplyLanguage
import com.lifepilot.domain.knowledge.KnowledgeSource
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.web.LookupResult
import com.lifepilot.domain.web.OnlineLookup
import com.lifepilot.domain.web.WebArticle
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import com.lifepilot.agent.presence.AssistantMood
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** One earlier turn of the conversation, as the model should see it. */
data class Turn(val role: ChatRole, val text: String)

sealed interface AssistantEvent {
    /** The model is reading the request (first use also loads it, which takes a few seconds). */
    data object Thinking : AssistantEvent

    /** More of the reply text. */
    data class Partial(val text: String) : AssistantEvent

    /**
     * The final message. [label] is set when an action ran; [pending] when it needs a yes;
     * [choices] when the user must pick which item they meant.
     */
    data class Finished(
        val text: String,
        val label: String? = null,
        val pending: PendingAction? = null,
        val choices: List<Choice> = emptyList(),
        val usedModel: Boolean,
    ) : AssistantEvent
}

/**
 * Decides what to do with a message and does it:
 * 1. Clear commands are handled by [CommandParser] at once, with no model.
 * 2. If the user turned it on, a knowledge question is looked up in Wikipedia ([lookUp]).
 * 3. Everything else goes to the local model, which must answer with one JSON action
 *    (see [ModelProtocol]); the action is then run by [ActionExecutor].
 * 4. Without a model, the user is told plainly what works and how to add one.
 * In the "my files", study and code modes, messages go to [KnowledgeHelper] instead: it only
 * writes text (with sources from the user's files where it used them) and never runs actions.
 */
class Assistant @Inject constructor(
    private val model: LanguageModel,
    private val executor: ActionExecutor,
    private val settings: AiSettingsRepository,
    private val memories: MemoryRepository,
    private val tasks: TaskRepository,
    private val time: TimeSource,
    private val helper: KnowledgeHelper,
    private val online: OnlineLookup,
    /** Shows others (RoboFace) when an answer is being worked on and how it went. */
    private val mood: AssistantMood = AssistantMood(),
) {

    fun respond(message: String, history: List<Turn>, mode: AssistantMode = AssistantMode.CHAT): Flow<AssistantEvent> {
        var last: AssistantEvent.Finished? = null
        return answer(message, history, mode)
            .onStart { mood.started() }
            .onEach { if (it is AssistantEvent.Finished) last = it }
            .onCompletion { mood.finished(didSomething = last?.label in DONE_LABELS) }
    }

    private fun answer(message: String, history: List<Turn>, mode: AssistantMode): Flow<AssistantEvent> = channelFlow {
        val config = settings.settings.first()
        // The language the user asked for in settings, or else the one they wrote in. App
        // messages (confirmations, errors) and the model's replies both use it.
        val language = when (config.replyLanguage) {
            ReplyLanguage.ENGLISH -> InputLanguage.ENGLISH
            ReplyLanguage.SINHALA -> InputLanguage.SINHALA
            ReplyLanguage.SAME_AS_USER -> LanguageDetector.detect(message)
        }
        val say = Phrases.of(language)

        if (mode != AssistantMode.CHAT) {
            helper.write(TextTask.Converse(mode, message, history)).collect { event ->
                when (event) {
                    TextEvent.Reading -> send(AssistantEvent.Thinking)
                    is TextEvent.Partial -> send(AssistantEvent.Partial(event.text))
                    is TextEvent.Finished -> {
                        val danger = DangerCheck.find(event.text)
                        val label = if (danger.isNotEmpty()) say.dangerous(danger.joinToString(", ")) else sourcesLabel(event.sources, say)
                        send(AssistantEvent.Finished(event.text, label = label, usedModel = true))
                    }
                    is TextEvent.Failed -> send(
                        AssistantEvent.Finished(
                            when (event.error) {
                                HelperError.NO_MODEL -> say.noModel()
                                HelperError.NOT_FOUND -> say.notInFiles()
                                HelperError.CANCELLED -> event.partialText.ifBlank { say.cancelled() }
                                HelperError.DOCUMENT_GONE, HelperError.FAILED -> say.failed()
                            },
                            usedModel = event.error != HelperError.NO_MODEL && event.error != HelperError.NOT_FOUND,
                        ),
                    )
                }
            }
            return@channelFlow
        }

        CommandParser.parse(message)?.let { action ->
            send(finish(executor.run(action, language), usedModel = false))
            return@channelFlow
        }

        send(AssistantEvent.Thinking)
        val question = WebQuestion.of(message)
        if (question != null && question.explicit && !config.onlineLookup) {
            send(AssistantEvent.Finished(say.lookupIsOff(), usedModel = false))
            return@channelFlow
        }
        var notChecked = false
        if (question != null && config.onlineLookup && !inMemories(question)) {
            val answered = lookUp(question, message, language, say)
            if (answered != null) {
                send(answered)
                return@channelFlow
            }
            notChecked = true
        }
        // What the model says alone, with what the user should know about it.
        fun reply(text: String) = AssistantEvent.Finished(
            listOfNotNull(text, say.notCheckedOnline().takeIf { notChecked }, say.seeDoctor().takeIf { question?.health == true }).joinToString("\n\n"),
            usedModel = true,
        )
        val streamer = ModelProtocol.ReplyStreamer()
        val request = GenerationRequest(
            messages = buildMessages(message, history, language, config.contextSize),
            grammar = ModelProtocol.GRAMMAR,
            maxTokens = if (config.batterySaver) 200 else 400,
            // Low temperature: steadier tool choices, still natural replies.
            temperature = 0.3f,
        )
        // Where the reply started repeating itself, if it did.
        var loopAt: Int? = null
        val result = try {
            model.generate(request) { piece ->
                if (loopAt != null) return@generate
                val text = streamer.feed(piece)
                if (streamer.isReply) {
                    RepeatGuard.loopStart(streamer.replyText)?.let { loopAt = it; model.cancel(); return@generate }
                }
                if (text.isNotEmpty()) trySend(AssistantEvent.Partial(text))
            }
        } catch (e: ModelUnavailableException) {
            send(AssistantEvent.Finished(e.message ?: say.noModel(), usedModel = false))
            return@channelFlow
        }
        loopAt?.let { at ->
            send(reply(streamer.replyText.take(at).trimEnd()))
            return@channelFlow
        }

        when (result.finish) {
            FinishReason.CANCELLED -> {
                send(AssistantEvent.Finished(streamer.replyText.ifBlank { say.cancelled() }, usedModel = true))
                return@channelFlow
            }
            FinishReason.ERROR, FinishReason.BAD_GRAMMAR, FinishReason.PROMPT_TOO_LONG -> {
                send(AssistantEvent.Finished(say.failed(), usedModel = true))
                return@channelFlow
            }
            FinishReason.STOP, FinishReason.LENGTH -> Unit
        }

        val action = ModelProtocol.parse(result.text)
        when {
            action is AgentAction.Reply -> send(reply(action.text))
            action != null -> send(finish(executor.run(grounded(action, message), language), usedModel = true))
            // Cut off by the length limit in the middle of a reply: keep what was said.
            streamer.isReply && streamer.replyText.isNotBlank() -> send(reply(streamer.replyText.trim() + "…"))
            else -> send(AssistantEvent.Finished(say.failed(), usedModel = true))
        }
    }

    /**
     * Answers from Wikipedia, or returns null when it cannot be reached and the model should
     * answer alone. "What is X" and all Sinhala and Singlish questions are answered with the
     * article's own sentences (quick, and a small model writes poor Sinhala); for other
     * questions the model picks the answer out of the article.
     */
    private suspend fun ProducerScope<AssistantEvent>.lookUp(question: WebQuestion, message: String, language: InputLanguage, say: Phrases): AssistantEvent.Finished? {
        val articles = when (val found = online.find(question.query, question.sinhala)) {
            is LookupResult.Found -> found.articles
            LookupResult.NothingFound -> emptyList()
            LookupResult.Unavailable ->
                return if (question.explicit) AssistantEvent.Finished(say.wikipediaUnreachable(), usedModel = false) else null
        }
        fun answer(text: String, used: List<WebArticle>, usedModel: Boolean): AssistantEvent.Finished {
            val health = question.health || used.any { WebQuestion.isHealth(it.text.take(HEALTH_AREA)) }
            return AssistantEvent.Finished(
                if (health) text + "\n\n" + say.seeDoctor() else text,
                label = say.fromWikipedia(used.joinToString(", ") { it.title }) + "\n" + used.first().url,
                usedModel = usedModel,
            )
        }
        if (question.definition) WebAnswer.definition(question, articles)?.let { return answer(it.text, listOf(it.article), usedModel = false) }

        WebAnswer.holder(question, message, articles)?.let { return answer(it.text, listOf(it.article), usedModel = false) }

        if (language == InputLanguage.ENGLISH && articles.isNotEmpty()) {
            val parts = WebAnswer.excerpts(question, message, articles, EXCERPTS)
            val sources = parts.mapIndexed { i, part -> Source(SourceRef(KnowledgeSource.DOCUMENT, i.toLong(), part.article.title), part.text) }
            var last: TextEvent? = null
            helper.write(TextTask.AskLookedUp(message, sources)).collect { event ->
                if (event is TextEvent.Partial) send(AssistantEvent.Partial(event.text))
                last = event
            }
            val result = last
            if (result is TextEvent.Finished) {
                // An answer that points to no source came from the part it shares most words with.
                val used = if (CITED.containsMatchIn(result.text)) result.sources.map { parts[it.itemId.toInt()].article } else listOf(WebAnswer.origin(result.text, parts))
                return answer(result.text.replace(CITED, ""), used, usedModel = true)
            }
            if (result is TextEvent.Failed && result.error == HelperError.CANCELLED) {
                return AssistantEvent.Finished(result.partialText.ifBlank { say.cancelled() }, usedModel = true)
            }
        }
        WebAnswer.bestSentences(question, message, articles)?.let { return answer(it.text, listOf(it.article), usedModel = false) }
        return AssistantEvent.Finished(say.askGoogle(), pending = PendingAction.Phone(PhoneAction.SearchWeb(question.query), language), usedModel = false)
    }

    /** "Who is Kamal?" is about the user's own life when a memory mentions Kamal: it is not sent. */
    private suspend fun inMemories(question: WebQuestion): Boolean {
        val asked = words(question.query)
        return asked.isNotEmpty() && memories.observeMemories().first().any { words(it.text).containsAll(asked) }
    }

    /**
     * Small models sometimes invent a date the user never gave, or leave out one they did.
     * The model's date words are kept only if every one of them is in the user's message;
     * otherwise the date is read from the user's own message, and if it has none, the task
     * gets no date.
     */
    internal fun grounded(action: AgentAction, message: String): AgentAction {
        if (action is AgentAction.DeleteTask) return action.copy(query = withUsersDate(action.query, message))
        if (action is AgentAction.CompleteTask) return action.copy(query = withUsersDate(action.query, message))
        if (action !is AgentAction.CreateTask) return action
        if (action.whenText.isNotBlank() && words(action.whenText).all { it in words(message) }) return action
        val fromUser = WhenParser.parse(message, LocalDateTime.ofInstant(time.now(), time.zone()))
        return when {
            fromUser.date != null || fromUser.time != null -> action.copy(whenText = message)
            action.whenText.isBlank() -> action
            else -> action.copy(whenText = "", remind = false)
        }
    }

    /**
     * When the user names a task by its date ("the buy rice one tomorrow at 9") and the model
     * leaves the date out, the user's date words are added back so the right task is found.
     */
    private fun withUsersDate(query: String, message: String): String {
        val now = LocalDateTime.ofInstant(time.now(), time.zone())
        val fromUser = WhenParser.parse(message, now)
        if (!fromUser.found || WhenParser.parse(query, now).found) return query
        val kept = words(fromUser.remainder)
        val dateWords = message.split(Regex("\\s+")).filter { w -> words(w).any { it !in kept } }
        return (query + " " + dateWords.joinToString(" ")).trim()
    }

    private fun words(text: String): Set<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}:.]+")).map { it.trim('.') }.filter { it.isNotEmpty() }.toSet()

    suspend fun confirm(pending: PendingAction): AssistantEvent.Finished = finish(executor.confirm(pending), usedModel = false).also(::react)

    suspend fun choose(choice: Choice): AssistantEvent.Finished = finish(executor.choose(choice.action), usedModel = false).also(::react)

    private fun react(result: AssistantEvent.Finished) = mood.react(didSomething = result.label in DONE_LABELS)

    fun decline(pending: PendingAction): AssistantEvent.Finished = finish(executor.decline(pending), usedModel = false)

    fun stop() = model.cancel()

    /** "From: Biology notes (p. 2), Trip plan" under an answer that used the user's files. */
    private fun sourcesLabel(sources: List<SourceRef>, say: Phrases): String? {
        if (sources.isEmpty()) return null
        // One entry per item, with its pages together: "Biology (p. 1, 3), memory".
        val names = sources.groupBy { ref ->
            when {
                ref.source == KnowledgeSource.MEMORY -> "memory"
                ref.title.isBlank() -> "note"
                else -> ref.title
            }
        }.map { (name, refs) ->
            val pages = refs.mapNotNull { it.page }.distinct().sorted()
            if (pages.isEmpty()) name else "$name (p. ${pages.joinToString(", ")})"
        }
        return say.fromSources(names.joinToString(", "))
    }

    /**
     * Loads the model and reads the fixed start of the prompt while the user is still typing,
     * so the first answer does not wait for it (about 30 s on a slow phone). Skipped in
     * battery saver and when no model is set up.
     */
    suspend fun warmUp() {
        val current = settings.settings.first()
        if (current.batterySaver || current.activeModelFile == null) return
        try {
            model.generate(
                GenerationRequest(listOf(ChatMessage(ChatRole.SYSTEM, ModelProtocol.SYSTEM_PROMPT + "\n\n")), maxTokens = 0),
            ) {}
        } catch (_: ModelUnavailableException) {
            // The chat shows the engine state; nothing else to do here.
        }
    }

    private fun finish(outcome: ActionOutcome, usedModel: Boolean): AssistantEvent.Finished = when (outcome) {
        is ActionOutcome.Done -> AssistantEvent.Finished(outcome.message, label = outcome.label.ifEmpty { null }, usedModel = usedModel)
        is ActionOutcome.NeedsConfirmation -> AssistantEvent.Finished(outcome.message, pending = outcome.pending, usedModel = usedModel)
        is ActionOutcome.NotDone -> AssistantEvent.Finished(outcome.message, usedModel = usedModel)
        is ActionOutcome.NeedsChoice -> AssistantEvent.Finished(outcome.message, choices = outcome.choices, usedModel = usedModel)
    }

    private suspend fun buildMessages(
        message: String,
        history: List<Turn>,
        language: InputLanguage,
        contextSize: Int,
    ): List<ChatMessage> {
        val system = ModelProtocol.SYSTEM_PROMPT + "\n\n" + contextBlock(message, language)
        // Keep the newest turns that fit: about 3 characters per token, with room for the answer.
        var budget = (contextSize - RESERVED_TOKENS) * CHARS_PER_TOKEN - system.length - message.length
        val kept = ArrayDeque<Turn>()
        for (turn in history.asReversed()) {
            budget -= turn.text.length + 20
            if (budget < 0 || kept.size >= MAX_HISTORY_TURNS) break
            kept.addFirst(turn)
        }
        return buildList {
            add(ChatMessage(ChatRole.SYSTEM, system))
            kept.forEach { add(ChatMessage(it.role, it.text)) }
            add(ChatMessage(ChatRole.USER, message))
        }
    }

    /** Date, what the user asked to be remembered, and today's tasks, kept short. */
    private suspend fun contextBlock(message: String, language: InputLanguage): String {
        val now = LocalDateTime.ofInstant(time.now(), time.zone())
        val today = now.toLocalDate()
        val replyIn = when (language) {
            InputLanguage.ENGLISH -> "English"
            InputLanguage.SINHALA -> "Sinhala (සිංහල)"
            InputLanguage.SINGLISH -> "Singlish (Sinhala written in English letters)"
        }
        val relevant = relevantMemories(message, memories.observeMemories().first())
        val dueToday = tasks.observeTasks().first().filter { it.isOpen && it.dueDate?.let { d -> d <= today } == true }.take(5)
        return buildString {
            append("Now: ").append(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH))).append('\n')
            append("Write replies in ").append(replyIn).append(".\n")
            if (relevant.isNotEmpty()) {
                append("What you know about the user:\n")
                relevant.forEach { append("- ").append(it.text).append('\n') }
            }
            if (dueToday.isNotEmpty()) {
                append("User's tasks due today: ").append(dueToday.joinToString("; ") { it.title }).append('\n')
            }
        }.trimEnd()
    }

    /**
     * Memories that share words with the message, best first, plus the newest ones as general
     * background. Word overlap for now; Phase 9 adds meaning-based search.
     */
    internal fun relevantMemories(message: String, all: List<Memory>): List<Memory> {
        if (all.isEmpty()) return emptyList()
        val scored = all.map { it to TextMatch.score(message, it.text) }.filter { it.second > 0.0 }.sortedByDescending { it.second }.map { it.first }
        val newest = all.sortedByDescending { it.updatedAt }
        return (scored + newest).distinctBy { it.id }.take(MAX_MEMORIES)
    }

    private companion object {
        /** Labels of actions that changed something: RoboFace looks pleased. */
        val DONE_LABELS = setOf(
            ActionExecutor.LABEL_TASK_ADDED, ActionExecutor.LABEL_REMINDER_ADDED, ActionExecutor.LABEL_TASK_DONE,
            ActionExecutor.LABEL_NOTE_SAVED, ActionExecutor.LABEL_MEMORY_SAVED, ActionExecutor.LABEL_HABIT_DONE,
            ActionExecutor.LABEL_FOCUS_STARTED, ActionExecutor.LABEL_PHONE,
        )
        /** Characters of Wikipedia text the model reads: about ten seconds on a slow phone. */
        const val EXCERPTS = 1_100
        const val HEALTH_AREA = 300
        val CITED = Regex("\\s*\\[\\d{1,2}]")
        const val RESERVED_TOKENS = 500
        const val CHARS_PER_TOKEN = 3
        const val MAX_HISTORY_TURNS = 8
        const val MAX_MEMORIES = 5
    }
}
