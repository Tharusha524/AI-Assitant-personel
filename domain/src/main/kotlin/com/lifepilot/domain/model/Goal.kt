package com.lifepilot.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class GoalStatus { ACTIVE, COMPLETED, ARCHIVED }

data class Milestone(val id: Long, val title: String, val targetDate: LocalDate?, val isDone: Boolean)

data class Goal(
    val id: Long,
    val title: String,
    val description: String,
    val targetDate: LocalDate?,
    val colorArgb: Int?,
    val status: GoalStatus,
    val createdAt: Instant,
    val completedAt: Instant?,
    val milestones: List<Milestone>,
) {
    val isActive: Boolean get() = status == GoalStatus.ACTIVE

    fun isOverdue(today: LocalDate): Boolean = isActive && targetDate != null && targetDate < today

    /** Days until the target date; negative when it has passed; null without a date. */
    fun daysLeft(today: LocalDate): Long? = targetDate?.let { ChronoUnit.DAYS.between(today, it) }

    fun toDraft() = GoalDraft(
        title = title,
        description = description,
        targetDate = targetDate,
        colorArgb = colorArgb,
        milestones = milestones.map { MilestoneDraft(it.title, it.targetDate, it.isDone) },
    )
}

/**
 * How far a goal has come. Milestones and linked tasks each count as one step; cancelled tasks
 * are left out. A completed goal is always 100 %. A goal with no steps yet shows 0 %.
 */
data class GoalProgress(val done: Int, val total: Int, val completed: Boolean) {
    val fraction: Float get() = when {
        completed -> 1f
        total == 0 -> 0f
        else -> done.toFloat() / total
    }

    companion object {
        fun of(goal: Goal, tasks: List<Task>): GoalProgress {
            val linked = tasks.filter { it.goalId == goal.id && it.status != TaskStatus.CANCELLED }
            return GoalProgress(
                done = goal.milestones.count { it.isDone } + linked.count { it.status == TaskStatus.COMPLETED },
                total = goal.milestones.size + linked.size,
                completed = goal.status == GoalStatus.COMPLETED,
            )
        }
    }
}

data class MilestoneDraft(val title: String, val targetDate: LocalDate? = null, val isDone: Boolean = false)

data class GoalDraft(
    val title: String,
    val description: String = "",
    val targetDate: LocalDate? = null,
    val colorArgb: Int? = null,
    val milestones: List<MilestoneDraft> = emptyList(),
) {
    fun normalized(): GoalDraft = copy(
        title = title.trim(),
        description = description.trim(),
        milestones = milestones.map { it.copy(title = it.title.trim()) }.filter { it.title.isNotEmpty() },
    )

    fun validate(): List<GoalDraftError> = buildList {
        if (title.isBlank()) add(GoalDraftError.TITLE_BLANK)
        if (title.length > TaskDraft.MAX_TITLE) add(GoalDraftError.TITLE_TOO_LONG)
        if (description.length > TaskDraft.MAX_DESCRIPTION) add(GoalDraftError.DESCRIPTION_TOO_LONG)
        if (milestones.size > MAX_MILESTONES) add(GoalDraftError.TOO_MANY_MILESTONES)
        if (milestones.any { it.title.length > TaskDraft.MAX_TITLE }) add(GoalDraftError.MILESTONE_TOO_LONG)
    }

    companion object {
        const val MAX_MILESTONES = 50
    }
}

enum class GoalDraftError { TITLE_BLANK, TITLE_TOO_LONG, DESCRIPTION_TOO_LONG, TOO_MANY_MILESTONES, MILESTONE_TOO_LONG }

class InvalidGoalException(val errors: List<GoalDraftError>) : IllegalArgumentException("Invalid goal: $errors")
