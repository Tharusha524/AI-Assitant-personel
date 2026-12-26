package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.model.InvalidNoteException
import com.lifepilot.domain.model.InvalidProjectException
import com.lifepilot.domain.model.MilestoneDraft
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.NoteDraftError
import com.lifepilot.domain.model.ProjectDashboard
import com.lifepilot.domain.model.ProjectDraft
import com.lifepilot.domain.model.ProjectDraftError
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private class OrganizerClock(var instant: Instant, private val zoneId: ZoneId) : TimeSource {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = zoneId
    fun advance(minutes: Long) { instant = instant.plus(Duration.ofMinutes(minutes)) }
}

@RunWith(AndroidJUnit4::class)
class OrganizerRepositoriesTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 26)
    private val clock = OrganizerClock(today.atTime(10, 0).atZone(zone).toInstant(), zone)

    private lateinit var db: LifePilotDatabase
    private lateinit var projects: DefaultProjectRepository
    private lateinit var notes: DefaultNoteRepository
    private lateinit var tasks: DefaultTaskRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java).build()
        projects = DefaultProjectRepository(db.projectDao(), clock)
        notes = DefaultNoteRepository(db.noteDao(), clock)
        tasks = DefaultTaskRepository(db.taskDao(), db.categoryDao(), clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun projectIsSavedWithDatesStatusAndMilestones() = runTest {
        val id = projects.create(
            ProjectDraft(
                name = " Final year project ",
                description = "Android app",
                startDate = today,
                deadline = today.plusMonths(4),
                status = ProjectStatus.PLANNING,
                milestones = listOf(MilestoneDraft("Proposal"), MilestoneDraft(" "), MilestoneDraft("Prototype", today.plusMonths(2))),
            ),
        )
        val p = projects.observeProject(id).first()!!
        assertEquals("Final year project", p.name)
        assertEquals(ProjectStatus.PLANNING, p.status)
        assertEquals(today.plusMonths(4), p.deadline)
        assertEquals(listOf("Proposal", "Prototype"), p.milestones.map { it.title })
        assertNull(p.completedAt)
    }

    @Test
    fun invalidProjectIsRejected() = runTest {
        try {
            projects.create(ProjectDraft("App", startDate = today, deadline = today.minusDays(1)))
            fail("expected InvalidProjectException")
        } catch (e: InvalidProjectException) {
            assertEquals(listOf(ProjectDraftError.DEADLINE_BEFORE_START), e.errors)
        }
        assertTrue(projects.observeProjects().first().isEmpty())
    }

    @Test
    fun completingKeepsTheFirstCompletionTimeAndReopeningClearsIt() = runTest {
        val id = projects.create(ProjectDraft("Thesis"))
        projects.setStatus(id, ProjectStatus.COMPLETED)
        val firstDone = projects.observeProject(id).first()!!.completedAt
        assertNotNull(firstDone)
        clock.advance(60)
        projects.update(id, ProjectDraft("Thesis v2", status = ProjectStatus.COMPLETED))
        assertEquals(firstDone, projects.observeProject(id).first()!!.completedAt)
        projects.setStatus(id, ProjectStatus.ACTIVE)
        assertNull(projects.observeProject(id).first()!!.completedAt)
    }

    @Test
    fun tasksJoinAProjectAndAGoalAtOnceAndDashboardCountsThem() = runTest {
        val projectId = projects.create(ProjectDraft("Thesis", milestones = listOf(MilestoneDraft("Outline"))))
        val a = tasks.create(TaskDraft(title = "Read papers", projectId = projectId, dueDate = today.minusDays(1)))
        tasks.create(TaskDraft(title = "Write intro", projectId = projectId))
        tasks.create(TaskDraft(title = "Unrelated"))
        tasks.setStatus(a, TaskStatus.COMPLETED)
        val milestone = projects.observeProject(projectId).first()!!.milestones.single()
        projects.setMilestoneDone(milestone.id, true)

        val project = projects.observeProject(projectId).first()!!
        val all = tasks.observeTasks().first()
        val dashboard = ProjectDashboard.of(project, all, today)
        assertEquals(2, dashboard.done)
        assertEquals(3, dashboard.total)
        assertEquals(1, dashboard.openTasks)
        assertEquals(0, dashboard.overdueTasks) // the overdue one is done
    }

    @Test
    fun deletingAProjectKeepsItsTasksAndNotes() = runTest {
        val projectId = projects.create(ProjectDraft("Thesis"))
        val taskId = tasks.create(TaskDraft(title = "Read papers", projectId = projectId))
        val noteId = notes.create(NoteDraft(body = "Ask supervisor", projectId = projectId))
        projects.delete(projectId)
        assertNull(tasks.observeTasks().first().single { it.id == taskId }.projectId)
        assertNull(notes.observeNote(noteId).first()!!.projectId)
    }

    @Test
    fun noteIsSavedWithLinksAndCategory() = runTest {
        val categoryId = tasks.createCategory("University", null)
        val taskId = tasks.create(TaskDraft(title = "Essay"))
        val id = notes.create(NoteDraft(title = " Sources ", body = "Smith 2020\n", categoryId = categoryId, taskId = taskId))
        val note = notes.observeNote(id).first()!!
        assertEquals("Sources", note.title)
        assertEquals("Smith 2020", note.body)
        assertEquals("University", note.category?.name)
        assertEquals(taskId, note.taskId)
        // Deleting the task keeps the note.
        tasks.delete(taskId)
        val kept = notes.observeNote(id).first()!!
        assertNull(kept.taskId)
        assertEquals("University", kept.category?.name)
    }

    @Test
    fun emptyNoteIsRejected() = runTest {
        try {
            notes.create(NoteDraft(title = " ", body = " \n "))
            fail("expected InvalidNoteException")
        } catch (e: InvalidNoteException) {
            assertEquals(listOf(NoteDraftError.EMPTY), e.errors)
        }
    }

    @Test
    fun notesListPinnedFirstThenMostRecentlyChanged() = runTest {
        val old = notes.create(NoteDraft(body = "old"))
        clock.advance(1)
        val newer = notes.create(NoteDraft(body = "newer"))
        clock.advance(1)
        val pinned = notes.create(NoteDraft(body = "pinned"))
        notes.setPinned(pinned, true)
        assertEquals(listOf(pinned, newer, old), notes.observeNotes().first().map { it.id })
        // Editing moves a note up; saving without a change does not.
        clock.advance(1)
        notes.update(old, NoteDraft(body = "old, edited"))
        assertEquals(listOf(pinned, old, newer), notes.observeNotes().first().map { it.id })
        clock.advance(1)
        notes.update(newer, NoteDraft(body = "newer"))
        assertEquals(listOf(pinned, old, newer), notes.observeNotes().first().map { it.id })
        notes.delete(old)
        assertEquals(listOf(pinned, newer), notes.observeNotes().first().map { it.id })
    }
}
