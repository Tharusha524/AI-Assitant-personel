package com.lifepilot.agent

import com.lifepilot.agent.phone.PhoneAction
import com.lifepilot.agent.phone.PhoneActions
import com.lifepilot.agent.time.WhenParser
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.ai.Memory
import com.lifepilot.domain.analytics.ReportPeriod
import com.lifepilot.domain.analytics.ReportReader
import com.lifepilot.domain.ai.MemoryRepository
import com.lifepilot.domain.model.FocusKind
import com.lifepilot.domain.model.Habit
import com.lifepilot.domain.model.InvalidTaskException
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.phone.PhoneApp
import com.lifepilot.domain.repository.FocusTimer
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import javax.inject.Inject

/** What happened when an action ran. */
sealed interface ActionOutcome {
    val message: String

    data class Done(override val message: String, val label: String) : ActionOutcome

    /** Needs a "yes" first: the UI shows [message] with Confirm and Cancel. */
    data class NeedsConfirmation(override val message: String, val pending: PendingAction) : ActionOutcome

    /** Nothing was changed; [message] says why or asks for what is missing. */
    data class NotDone(override val message: String) : ActionOutcome

    /** Several items fit: the UI shows [message] with one button per [choices]. */
    data class NeedsChoice(override val message: String, val choices: List<Choice>) : ActionOutcome
}

/** One answer to "which one?", shown as a button; picking it runs the action on that item. */
data class Choice(val label: String, val action: ChosenAction)

/** The action the user started, now on one item they picked by tapping. */
sealed interface ChosenAction {
    val language: InputLanguage

    data class CompleteTask(val taskId: Long, override val language: InputLanguage) : ChosenAction
    data class DeleteTask(val taskId: Long, override val language: InputLanguage) : ChosenAction
    data class Forget(val memoryId: Long, override val language: InputLanguage) : ChosenAction
    data class LogHabit(val habitId: Long, override val language: InputLanguage) : ChosenAction
    data class OpenApp(val app: PhoneApp, override val language: InputLanguage) : ChosenAction
}

/** A sensitive action waiting for the user's confirmation. */
sealed interface PendingAction {
    val language: InputLanguage

    data class DeleteTask(val taskId: Long, val title: String, override val language: InputLanguage) : PendingAction
    data class ForgetMemory(val memoryId: Long, val text: String, override val language: InputLanguage) : PendingAction
    data class Phone(val action: PhoneAction, override val language: InputLanguage) : PendingAction
}

/**
 * Carries out [AgentAction]s with the app's repositories. Validation is the same as in the
 * screens (the repositories refuse bad data), and deleting always needs confirmation.
 */
class ActionExecutor @Inject constructor(
    private val tasks: TaskRepository,
    private val notes: NoteRepository,
    private val habits: HabitRepository,
    private val focus: FocusTimer,
    private val memories: MemoryRepository,
    private val reports: ReportReader,
    private val time: TimeSource,
    private val phone: PhoneActions,
) {

    suspend fun run(action: AgentAction, language: InputLanguage): ActionOutcome {
        val say = Phrases.of(language)
        return try {
            when (action) {
                is AgentAction.Reply -> ActionOutcome.Done(action.text, label = "")
                is AgentAction.CreateTask -> createTask(action, say)
                is AgentAction.ListTasks -> listTasks(action.range, say)
                is AgentAction.CompleteTask -> completeTask(action.query, say, language)
                is AgentAction.DeleteTask -> deleteTask(action.query, say, language)
                is AgentAction.CreateNote -> createNote(action.text, say)
                is AgentAction.Remember -> remember(action.text, say)
                is AgentAction.Forget -> forget(action.query, say, language)
                is AgentAction.LogHabit -> logHabit(action.query, say, language)
                is AgentAction.StartFocus -> startFocus(action.minutes, say)
                is AgentAction.WeekSummary -> weekSummary(action.lastWeek, say)
                is AgentAction.Phone -> phone.run(action.action, language)
                is AgentAction.GuessedPhone -> phone.ask(action.action, language)
            }
        } catch (e: InvalidTaskException) {
            ActionOutcome.NotDone(say.failed())
        } catch (e: IllegalArgumentException) {
            ActionOutcome.NotDone(say.failed())
        }
    }

    suspend fun confirm(pending: PendingAction): ActionOutcome {
        val say = Phrases.of(pending.language)
        return when (pending) {
            is PendingAction.DeleteTask -> {
                tasks.delete(pending.taskId)
                ActionOutcome.Done(say.deletedTask(pending.title), label = LABEL_TASK_DELETED)
            }
            is PendingAction.ForgetMemory -> {
                memories.delete(pending.memoryId)
                ActionOutcome.Done(say.forgot(pending.text), label = LABEL_MEMORY_DELETED)
            }
            is PendingAction.Phone -> phone.run(pending.action, pending.language)
        }
    }

    /** Runs the action the user started on the item they tapped. Gone items are said so. */
    suspend fun choose(chosen: ChosenAction): ActionOutcome {
        val say = Phrases.of(chosen.language)
        return when (chosen) {
            is ChosenAction.CompleteTask -> tasks.observeTasks().first().find { it.id == chosen.taskId && it.isOpen }
                ?.let { completeTask(it, say) } ?: ActionOutcome.NotDone(say.failed())
            is ChosenAction.DeleteTask -> tasks.observeTasks().first().find { it.id == chosen.taskId }
                ?.let { askDeleteTask(it, say, chosen.language) } ?: ActionOutcome.NotDone(say.failed())
            is ChosenAction.Forget -> memories.observeMemories().first().find { it.id == chosen.memoryId }
                ?.let { askForget(it, say, chosen.language) } ?: ActionOutcome.NotDone(say.failed())
            is ChosenAction.LogHabit -> habits.observeHabits().first().find { it.id == chosen.habitId && !it.archived }
                ?.let { logHabit(it, say) } ?: ActionOutcome.NotDone(say.failed())
            is ChosenAction.OpenApp -> phone.open(chosen.app, chosen.language)
        }
    }

    fun decline(pending: PendingAction): ActionOutcome = ActionOutcome.Done(Phrases.of(pending.language).cancelled(), label = "")

    // ---- Week summary

    private suspend fun weekSummary(lastWeek: Boolean, say: Phrases): ActionOutcome {
        val report = reports.read(ReportPeriod.WEEK, if (lastWeek) -1 else 0, time.zonedNow())
        if (report.isEmpty) return ActionOutcome.Done(say.quietWeek(lastWeek), label = LABEL_LISTED)
        return ActionOutcome.Done(
            say.weekSummary(lastWeek, report.tasks.completed, report.tasks.completedBefore, report.focus.minutes, report.habits.percent),
            label = LABEL_LISTED,
        )
    }

    // ---- Tasks

    private suspend fun createTask(action: AgentAction.CreateTask, say: Phrases): ActionOutcome {
        val now = LocalDateTime.ofInstant(time.now(), time.zone())
        val today = now.toLocalDate()
        // The date comes from the user's own words, never from the model's arithmetic.
        val parsed = WhenParser.parse(action.whenText.ifBlank { action.title }, now)
        val title = cleanTitle(WhenParser.parse(action.title, now).remainder).ifBlank {
            if (action.remind) DEFAULT_REMINDER_TITLE else return ActionOutcome.NotDone(say.noTitle())
        }

        if (parsed.date != null && parsed.time != null && LocalDateTime.of(parsed.date, parsed.time) <= now) {
            return ActionOutcome.NotDone(say.timePassed(say.at(parsed.date, parsed.time, today)))
        }
        if (parsed.date != null && parsed.time == null && parsed.date < today) {
            return ActionOutcome.NotDone(say.timePassed(say.day(parsed.date, today)))
        }

        val draft = TaskDraft(
            title = title.take(TITLE_LIMIT),
            priority = action.priority?.let { p -> Priority.entries.firstOrNull { it.name.equals(p, ignoreCase = true) } } ?: Priority.MEDIUM,
            dueDate = parsed.date,
            dueTime = parsed.time,
            // A reminder needs a time; "remind me tomorrow" without one is a task for tomorrow.
            reminderMinutesBefore = if (action.remind && parsed.time != null) 0 else null,
        )
        tasks.create(draft)

        val whenText = parsed.date?.let { say.at(it, parsed.time, today) }
        val message = buildString {
            append(say.taskAdded(draft.title, whenText, reminder = draft.reminderMinutesBefore != null))
            if (parsed.ambiguousAmPm && parsed.time != null) append(' ').append(say.guessedPm(say.time(parsed.time)))
        }
        return ActionOutcome.Done(message, label = if (draft.reminderMinutesBefore != null) LABEL_REMINDER_ADDED else LABEL_TASK_ADDED)
    }

    private suspend fun listTasks(range: TaskRange, say: Phrases): ActionOutcome {
        val now = LocalDateTime.ofInstant(time.now(), time.zone())
        val today = now.toLocalDate()
        val open = tasks.observeTasks().first().filter { it.isOpen }
        val chosen = when (range) {
            TaskRange.TODAY -> open.filter { it.dueDate?.let { d -> d <= today } == true }
            TaskRange.TOMORROW -> open.filter { it.dueDate == today.plusDays(1) }
            TaskRange.WEEK -> open.filter { it.dueDate?.let { d -> d <= today.plusDays(7) } == true }
            TaskRange.OVERDUE -> open.filter { it.isOverdue(today, now.toLocalTime()) }
            TaskRange.ALL -> open
        }.sortedWith(compareBy<Task, java.time.LocalDate?>(nullsLast()) { it.dueDate }.thenBy(nullsLast()) { it.dueTime })

        if (chosen.isEmpty()) return ActionOutcome.Done(say.noTasks(range), label = LABEL_LISTED)
        val message = buildString {
            append(say.tasksHeader(range, chosen.size))
            chosen.take(LIST_LIMIT).forEach { task ->
                append("\n• ").append(task.title)
                val due = task.dueDate
                when {
                    task.isOverdue(today, now.toLocalTime()) -> append(" (").append(say.overdue()).append(')')
                    due != null && (range != TaskRange.TODAY || task.dueTime != null) ->
                        append(" — ").append(say.at(due, task.dueTime, today))
                }
            }
            if (chosen.size > LIST_LIMIT) append('\n').append(say.moreTasks(chosen.size - LIST_LIMIT))
        }
        return ActionOutcome.Done(message, label = LABEL_LISTED)
    }

    private suspend fun completeTask(query: String, say: Phrases, language: InputLanguage): ActionOutcome {
        val open = tasks.observeTasks().first().filter { it.isOpen }
        return when (val match = matchTask(query, open)) {
            is TextMatch.Result.None -> ActionOutcome.NotDone(say.notFound(query.trim()))
            is TextMatch.Result.Several -> whichTask(match.items, say) { ChosenAction.CompleteTask(it.id, language) }
            is TextMatch.Result.One -> completeTask(match.item, say)
        }
    }

    private suspend fun completeTask(task: Task, say: Phrases): ActionOutcome {
        val result = tasks.complete(task.id)
        return ActionOutcome.Done(say.completed(task.title, next = result?.nextOccurrenceId != null), label = LABEL_TASK_DONE)
    }

    private suspend fun deleteTask(query: String, say: Phrases, language: InputLanguage): ActionOutcome {
        val all = tasks.observeTasks().first()
        return when (val match = matchTask(query, all)) {
            is TextMatch.Result.None -> ActionOutcome.NotDone(say.notFound(query.trim()))
            is TextMatch.Result.Several -> whichTask(match.items, say) { ChosenAction.DeleteTask(it.id, language) }
            is TextMatch.Result.One -> askDeleteTask(match.item, say, language)
        }
    }

    private fun askDeleteTask(task: Task, say: Phrases, language: InputLanguage) = ActionOutcome.NeedsConfirmation(
        say.confirmDeleteTask(task.title),
        PendingAction.DeleteTask(task.id, task.title, language),
    )

    /**
     * The task the user means. Date words in [query] ("buy rice tomorrow at 9") are not part
     * of the title: they pick between tasks with the same name.
     */
    private fun matchTask(query: String, candidates: List<Task>): TextMatch.Result<Task> {
        val parsed = WhenParser.parse(query, LocalDateTime.ofInstant(time.now(), time.zone()))
        val match = TextMatch.best(parsed.remainder.ifBlank { query }, candidates) { it.title }
        if (match !is TextMatch.Result.Several || !parsed.found) return match
        val sameDay = match.items.filter { t ->
            (parsed.date == null || t.dueDate == parsed.date) && (parsed.time == null || t.dueTime == parsed.time)
        }
        return when (sameDay.size) {
            0 -> match
            1 -> TextMatch.Result.One(sameDay.single())
            else -> TextMatch.Result.Several(sameDay)
        }
    }

    /** "Which one?" with a button per task, and each task's date when two have the same name. */
    private fun whichTask(options: List<Task>, say: Phrases, action: (Task) -> ChosenAction): ActionOutcome {
        val today = time.today()
        val choices = options.map { t ->
            val due = t.dueDate
            val twin = options.count { it.title.equals(t.title, ignoreCase = true) } > 1
            Choice(if (twin && due != null) "${t.title} (${say.at(due, t.dueTime, today)})" else t.title, action(t))
        }
        return ActionOutcome.NeedsChoice(say.whichOne(choices.map { it.label }), choices)
    }

    // ---- Notes, memory, habits, focus

    private suspend fun createNote(text: String, say: Phrases): ActionOutcome {
        val body = text.trim()
        if (body.isEmpty()) return ActionOutcome.NotDone(say.failed())
        val firstLine = body.lineSequence().first().take(NOTE_TITLE_LIMIT)
        notes.create(NoteDraft(title = firstLine, body = body))
        return ActionOutcome.Done(say.noteSaved(), label = LABEL_NOTE_SAVED)
    }

    private suspend fun remember(text: String, say: Phrases): ActionOutcome {
        val fact = text.trim().trimEnd('.').take(MemoryRepository.MAX_LENGTH)
        if (fact.isEmpty()) return ActionOutcome.NotDone(say.failed())
        memories.add(fact)
        return ActionOutcome.Done(say.remembered(fact), label = LABEL_MEMORY_SAVED)
    }

    private suspend fun forget(query: String, say: Phrases, language: InputLanguage): ActionOutcome {
        val all = memories.observeMemories().first()
        return when (val match = TextMatch.best(query, all) { it.text }) {
            is TextMatch.Result.None -> ActionOutcome.NotDone(say.noMemory(query.trim()))
            is TextMatch.Result.Several -> {
                val choices = match.items.map { Choice(it.text, ChosenAction.Forget(it.id, language)) }
                ActionOutcome.NeedsChoice(say.whichOne(choices.map { it.label }), choices)
            }
            is TextMatch.Result.One -> askForget(match.item, say, language)
        }
    }

    private fun askForget(memory: Memory, say: Phrases, language: InputLanguage) = ActionOutcome.NeedsConfirmation(
        say.confirmForget(memory.text),
        PendingAction.ForgetMemory(memory.id, memory.text, language),
    )

    private suspend fun logHabit(query: String, say: Phrases, language: InputLanguage): ActionOutcome {
        val active = habits.observeHabits().first().filter { !it.archived }
        return when (val match = TextMatch.best(query, active) { it.title }) {
            is TextMatch.Result.None -> ActionOutcome.NotDone(say.notFound(query.trim()))
            is TextMatch.Result.Several -> {
                val choices = match.items.map { Choice(it.title, ChosenAction.LogHabit(it.id, language)) }
                ActionOutcome.NeedsChoice(say.whichOne(choices.map { it.label }), choices)
            }
            is TextMatch.Result.One -> logHabit(match.item, say)
        }
    }

    private suspend fun logHabit(habit: Habit, say: Phrases): ActionOutcome {
        if (time.today() in habit.checks) return ActionOutcome.Done(say.habitAlreadyDone(habit.title), label = LABEL_HABIT_DONE)
        habits.setDone(habit.id, time.today(), true)
        return ActionOutcome.Done(say.habitDone(habit.title), label = LABEL_HABIT_DONE)
    }

    private suspend fun startFocus(minutes: Int, say: Phrases): ActionOutcome {
        val length = minutes.coerceIn(1, 180)
        focus.start(FocusKind.FOCUS, length, taskId = null)
        return ActionOutcome.Done(say.focusStarted(length), label = LABEL_FOCUS_STARTED)
    }

    private fun cleanTitle(text: String): String = text
        .replace(Regex("^(?:to|about|that|for|on|at)\\s+", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s+(?:to|for|on|at|by)$", RegexOption.IGNORE_CASE), "")
        .trim()
        .trim(',', '.', '!', '?', ':', '-', ' ')
        .replaceFirstChar { it.uppercaseChar() }

    companion object {
        const val DEFAULT_REMINDER_TITLE = "Reminder"
        private const val TITLE_LIMIT = 200
        private const val NOTE_TITLE_LIMIT = 80
        private const val LIST_LIMIT = 10

        // Labels shown under assistant messages; translated by the UI.
        const val LABEL_TASK_ADDED = "task_added"
        const val LABEL_REMINDER_ADDED = "reminder_added"
        const val LABEL_TASK_DONE = "task_done"
        const val LABEL_TASK_DELETED = "task_deleted"
        const val LABEL_LISTED = "listed"
        const val LABEL_NOTE_SAVED = "note_saved"
        const val LABEL_MEMORY_SAVED = "memory_saved"
        const val LABEL_MEMORY_DELETED = "memory_deleted"
        const val LABEL_HABIT_DONE = "habit_done"
        const val LABEL_FOCUS_STARTED = "focus_started"
        const val LABEL_PHONE = "phone_done"
    }
}
