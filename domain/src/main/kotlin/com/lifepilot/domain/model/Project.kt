package com.lifepilot.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ProjectStatus {
    PLANNING, ACTIVE, ON_HOLD, COMPLETED, CANCELLED;

    val isOpen: Boolean get() = this == PLANNING || this == ACTIVE || this == ON_HOLD
}

/**
 * A larger piece of work. Tasks join a project through `Task.projectId`; a task can also have a
 * category, a goal and tags at the same time, so it shows in each of those views without being
 * copied.
 */
data class Project(
    val id: Long,
    val name: String,
    val description: String,
    val startDate: LocalDate?,
    val deadline: LocalDate?,
    val status: ProjectStatus,
    val colorArgb: Int?,
    val createdAt: Instant,
    val completedAt: Instant?,
    val milestones: List<Milestone>,
) {
    fun isOverdue(today: LocalDate): Boolean = status.isOpen && deadline != null && deadline < today

    /** Days until the deadline; negative when it has passed; null without one. */
    fun daysLeft(today: LocalDate): Long? = deadline?.let { ChronoUnit.DAYS.between(today, it) }

    fun toDraft() = ProjectDraft(
        name = name,
        description = description,
        startDate = startDate,
        deadline = deadline,
        status = status,
        colorArgb = colorArgb,
        milestones = milestones.map { MilestoneDraft(it.title, it.targetDate, it.isDone) },
    )
}

/** How a project is doing against its dates. */
enum class ScheduleHealth { NO_DATES, ON_TRACK, BEHIND, OVERDUE, DONE }

/** Everything the project dashboard shows, worked out from the project and its tasks. */
data class ProjectDashboard(
    /** Done milestones and completed tasks over all milestones and tasks that are not cancelled. */
    val done: Int,
    val total: Int,
    val openTasks: Int,
    val completedTasks: Int,
    val overdueTasks: Int,
    /** Open tasks due in the next 7 days (today included). */
    val dueSoon: Int,
    val nextMilestone: Milestone?,
    /** Share of the time from start to deadline that has passed (0..1), when both are set. */
    val timeElapsed: Float?,
    val health: ScheduleHealth,
) {
    val progress: Float get() = if (total == 0) 0f else done.toFloat() / total

    companion object {
        /** A project is "behind" when the time used is this much ahead of the work done. */
        const val BEHIND_MARGIN = 0.15f

        fun of(project: Project, tasks: List<Task>, today: LocalDate): ProjectDashboard {
            val linked = tasks.filter { it.projectId == project.id && it.status != TaskStatus.CANCELLED }
            val completed = linked.count { it.status == TaskStatus.COMPLETED }
            val open = linked.filter { it.isOpen }
            val done = project.milestones.count { it.isDone } + completed
            val total = project.milestones.size + linked.size
            val start = project.startDate
            val deadline = project.deadline
            val elapsed = if (start != null && deadline != null && deadline > start) {
                (ChronoUnit.DAYS.between(start, today).toFloat() / ChronoUnit.DAYS.between(start, deadline)).coerceIn(0f, 1f)
            } else {
                null
            }
            val progress = if (total == 0) 0f else done.toFloat() / total
            val health = when {
                project.status == ProjectStatus.COMPLETED -> ScheduleHealth.DONE
                project.isOverdue(today) -> ScheduleHealth.OVERDUE
                elapsed == null -> ScheduleHealth.NO_DATES
                elapsed - progress > BEHIND_MARGIN -> ScheduleHealth.BEHIND
                else -> ScheduleHealth.ON_TRACK
            }
            return ProjectDashboard(
                done = done,
                total = total,
                openTasks = open.size,
                completedTasks = completed,
                overdueTasks = open.count { it.dueDate != null && it.dueDate < today },
                dueSoon = open.count { it.dueDate != null && it.dueDate >= today && it.dueDate < today.plusDays(7) },
                nextMilestone = project.milestones
                    .filterNot { it.isDone }
                    .sortedWith(compareBy<Milestone, LocalDate?>(nullsLast()) { it.targetDate })
                    .firstOrNull(),
                timeElapsed = elapsed,
                health = health,
            )
        }
    }
}

data class ProjectDraft(
    val name: String,
    val description: String = "",
    val startDate: LocalDate? = null,
    val deadline: LocalDate? = null,
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val colorArgb: Int? = null,
    val milestones: List<MilestoneDraft> = emptyList(),
) {
    fun normalized(): ProjectDraft = copy(
        name = name.trim(),
        description = description.trim(),
        milestones = milestones.map { it.copy(title = it.title.trim()) }.filter { it.title.isNotEmpty() },
    )

    fun validate(): List<ProjectDraftError> = buildList {
        if (name.isBlank()) add(ProjectDraftError.NAME_BLANK)
        if (name.length > TaskDraft.MAX_TITLE) add(ProjectDraftError.NAME_TOO_LONG)
        if (description.length > TaskDraft.MAX_DESCRIPTION) add(ProjectDraftError.DESCRIPTION_TOO_LONG)
        if (startDate != null && deadline != null && deadline < startDate) add(ProjectDraftError.DEADLINE_BEFORE_START)
        if (milestones.size > GoalDraft.MAX_MILESTONES) add(ProjectDraftError.TOO_MANY_MILESTONES)
        if (milestones.any { it.title.length > TaskDraft.MAX_TITLE }) add(ProjectDraftError.MILESTONE_TOO_LONG)
    }
}

enum class ProjectDraftError { NAME_BLANK, NAME_TOO_LONG, DESCRIPTION_TOO_LONG, DEADLINE_BEFORE_START, TOO_MANY_MILESTONES, MILESTONE_TOO_LONG }

class InvalidProjectException(val errors: List<ProjectDraftError>) : IllegalArgumentException("Invalid project: $errors")
