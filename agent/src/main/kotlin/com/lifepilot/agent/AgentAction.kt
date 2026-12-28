package com.lifepilot.agent

import com.lifepilot.agent.phone.PhoneAction

/**
 * Everything the assistant can do. Each action is carried out by [ActionExecutor] with the
 * app's own repositories, the same code the screens use, so nothing is simulated.
 */
sealed interface AgentAction {
    /** A plain answer, no action. */
    data class Reply(val text: String) : AgentAction

    data class CreateTask(val title: String, val whenText: String, val remind: Boolean, val priority: String? = null) : AgentAction
    data class ListTasks(val range: TaskRange) : AgentAction
    data class CompleteTask(val query: String) : AgentAction
    data class DeleteTask(val query: String) : AgentAction
    data class CreateNote(val text: String) : AgentAction
    data class Remember(val text: String) : AgentAction
    data class Forget(val query: String) : AgentAction
    data class LogHabit(val query: String) : AgentAction
    data class StartFocus(val minutes: Int) : AgentAction

    /** "How was my week?": read from the same report as the Insights screen. */
    data class WeekSummary(val lastWeek: Boolean) : AgentAction

    /** Something on the phone itself. Only [CommandParser] makes these, never the language model. */
    data class Phone(val action: PhoneAction) : AgentAction

    /** Probably [action], but not said clearly: the user is asked first. */
    data class GuessedPhone(val action: PhoneAction) : AgentAction
}

enum class TaskRange { TODAY, TOMORROW, WEEK, OVERDUE, ALL }
