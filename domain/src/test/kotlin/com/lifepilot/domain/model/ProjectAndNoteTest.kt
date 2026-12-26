package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ProjectAndNoteTest {

    private val today = LocalDate.of(2026, 12, 26)

    private fun project(
        start: LocalDate? = null,
        deadline: LocalDate? = null,
        status: ProjectStatus = ProjectStatus.ACTIVE,
        milestones: List<Milestone> = emptyList(),
    ) = Project(1, "Thesis", "", start, deadline, status, null, Instant.EPOCH, null, milestones)

    private fun task(id: Long, status: TaskStatus = TaskStatus.NOT_STARTED, due: LocalDate? = null, projectId: Long? = 1) =
        testTask(id = id, status = status, due = due).copy(projectId = projectId)

    @Test
    fun dashboardCountsTasksAndMilestones() {
        val p = project(milestones = listOf(Milestone(1, "Outline", today.plusDays(3), true), Milestone(2, "Draft", today.plusDays(10), false)))
        val tasks = listOf(
            task(1, TaskStatus.COMPLETED),
            task(2, due = today.minusDays(1)), // overdue
            task(3, due = today.plusDays(2)), // due soon
            task(4, due = today.plusDays(9)),
            task(5, TaskStatus.CANCELLED), // left out
            task(6, projectId = 99), // other project
        )
        val d = ProjectDashboard.of(p, tasks, today)
        assertEquals(2, d.done) // one milestone + one task
        assertEquals(6, d.total) // two milestones + four tasks
        assertEquals(3, d.openTasks)
        assertEquals(1, d.completedTasks)
        assertEquals(1, d.overdueTasks)
        assertEquals(1, d.dueSoon)
        assertEquals("Draft", d.nextMilestone?.title)
        assertEquals(ScheduleHealth.NO_DATES, d.health)
    }

    @Test
    fun healthComparesTimeUsedWithWorkDone() {
        val milestones = listOf(Milestone(1, "A", null, true), Milestone(2, "B", null, false), Milestone(3, "C", null, false), Milestone(4, "D", null, false))
        // Half the time gone, a quarter of the work done: behind.
        val behind = ProjectDashboard.of(project(today.minusDays(10), today.plusDays(10), milestones = milestones), emptyList(), today)
        assertEquals(0.5f, behind.timeElapsed!!, 0.001f)
        assertEquals(ScheduleHealth.BEHIND, behind.health)
        // A fifth of the time gone, a quarter done: on track.
        val onTrack = ProjectDashboard.of(project(today.minusDays(2), today.plusDays(8), milestones = milestones), emptyList(), today)
        assertEquals(ScheduleHealth.ON_TRACK, onTrack.health)
        assertEquals(ScheduleHealth.OVERDUE, ProjectDashboard.of(project(today.minusDays(9), today.minusDays(1)), emptyList(), today).health)
        assertEquals(ScheduleHealth.DONE, ProjectDashboard.of(project(status = ProjectStatus.COMPLETED, deadline = today.minusDays(1)), emptyList(), today).health)
    }

    @Test
    fun emptyProjectHasZeroProgressAndNoNextMilestone() {
        val d = ProjectDashboard.of(project(), emptyList(), today)
        assertEquals(0f, d.progress, 0f)
        assertNull(d.nextMilestone)
        assertNull(d.timeElapsed)
    }

    @Test
    fun projectDraftValidation() {
        assertEquals(listOf(ProjectDraftError.NAME_BLANK), ProjectDraft("  ").normalized().validate())
        assertEquals(
            listOf(ProjectDraftError.DEADLINE_BEFORE_START),
            ProjectDraft("App", startDate = today, deadline = today.minusDays(1)).validate(),
        )
        val clean = ProjectDraft(" App ", milestones = listOf(MilestoneDraft(" "), MilestoneDraft(" Beta "))).normalized()
        assertEquals("App", clean.name)
        assertEquals(listOf("Beta"), clean.milestones.map { it.title })
        assertTrue(clean.validate().isEmpty())
    }

    @Test
    fun overdueOnlyWhileOpen() {
        assertTrue(project(deadline = today.minusDays(1)).isOverdue(today))
        assertTrue(!project(deadline = today.minusDays(1), status = ProjectStatus.COMPLETED).isOverdue(today))
        assertEquals(-1L, project(deadline = today.minusDays(1)).daysLeft(today))
    }

    private fun note(id: Long, title: String, body: String, pinned: Boolean = false, updated: Long = id, category: Category? = null, projectId: Long? = null) =
        Note(id, title, body, category, null, projectId, pinned, Instant.EPOCH, Instant.ofEpochSecond(updated))

    @Test
    fun noteDisplayTitleFallsBackToFirstLine() {
        assertEquals("Buy milk", note(1, "", "\n  Buy milk  \nand eggs").displayTitle)
        assertEquals("Groceries", note(1, "Groceries", "Buy milk").displayTitle)
    }

    @Test
    fun noteDraftNeedsTitleOrText() {
        assertEquals(listOf(NoteDraftError.EMPTY), NoteDraft(" ", "  ").normalized().validate())
        assertTrue(NoteDraft(body = "idea").validate().isEmpty())
        assertEquals(listOf(NoteDraftError.BODY_TOO_LONG), NoteDraft(body = "x".repeat(NoteDraft.MAX_BODY + 1)).validate())
    }

    @Test
    fun noteQuerySearchesAllWordsAndPutsPinnedFirst() {
        val uni = Category(5, "University", null)
        val notes = listOf(
            note(1, "Lecture", "Graph theory basics", updated = 10, category = uni),
            note(2, "Shopping", "milk eggs", updated = 30),
            note(3, "Ideas", "graph app for theory class", pinned = true, updated = 5, projectId = 7),
        )
        assertEquals(listOf(3L, 2L, 1L), NoteQuery().apply(notes).map { it.id })
        assertEquals(listOf(3L, 1L), NoteQuery(text = "THEORY graph").apply(notes).map { it.id })
        assertEquals(listOf(1L), NoteQuery(text = "university").apply(notes).map { it.id })
        assertEquals(listOf(1L), NoteQuery(categoryId = 5).apply(notes).map { it.id })
        assertEquals(listOf(3L), NoteQuery(projectId = 7).apply(notes).map { it.id })
    }
}
