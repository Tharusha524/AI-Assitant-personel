package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.FixedTimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.model.InvalidTaskException
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Recurrence
import com.lifepilot.domain.model.RecurrenceFrequency
import com.lifepilot.domain.model.SubtaskDraft
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.TaskDraftError
import com.lifepilot.domain.model.TaskStatus
import com.lifepilot.domain.repository.DueChange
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class DefaultTaskRepositoryTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 25)
    private val time = FixedTimeSource(today.atTime(10, 0).atZone(zone).toInstant(), zone)

    private lateinit var db: LifePilotDatabase
    private lateinit var repo: DefaultTaskRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java)
            .build()
        repo = DefaultTaskRepository(db.taskDao(), db.categoryDao(), time)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun createSavesEveryFieldWithSubtasksAndTags() = runTest {
        val categoryId = repo.createCategory("University", 0xFF3557D6.toInt())
        val id = repo.create(
            TaskDraft(
                title = "  Lab report ",
                description = "Section 3",
                categoryId = categoryId,
                priority = Priority.HIGH,
                dueDate = today.plusDays(2),
                dueTime = LocalTime.of(17, 30),
                estimatedMinutes = 90,
                subtasks = listOf(SubtaskDraft("Data"), SubtaskDraft("Write-up")),
                tags = listOf("exam", "Exam", "lab"),
            ),
        )
        val task = repo.observeTask(id).first()!!
        assertEquals("Lab report", task.title)
        assertEquals("University", task.category?.name)
        assertEquals(Priority.HIGH, task.priority)
        assertEquals(today.plusDays(2), task.dueDate)
        assertEquals(LocalTime.of(17, 30), task.dueTime)
        assertEquals(90, task.estimatedMinutes)
        assertEquals(listOf("Data", "Write-up"), task.subtasks.map { it.title })
        assertEquals(listOf("exam", "lab"), task.tags.map { it.name })
    }

    @Test
    fun invalidDraftIsRejectedAndNothingIsSaved() = runTest {
        try {
            repo.create(TaskDraft(title = "   "))
            fail("Expected InvalidTaskException")
        } catch (e: InvalidTaskException) {
            assertEquals(listOf(TaskDraftError.TITLE_BLANK), e.errors)
        }
        assertTrue(repo.observeTasks().first().isEmpty())
    }

    @Test
    fun updateReplacesSubtasksAndTagsAndCountsPostponing() = runTest {
        val id = repo.create(TaskDraft("Essay", dueDate = today, subtasks = listOf(SubtaskDraft("Outline")), tags = listOf("old")))
        repo.update(id, TaskDraft("Essay v2", dueDate = today.plusDays(3), subtasks = listOf(SubtaskDraft("Draft", true)), tags = listOf("new")))

        val task = repo.observeTask(id).first()!!
        assertEquals("Essay v2", task.title)
        assertEquals(listOf("Draft"), task.subtasks.map { it.title })
        assertTrue(task.subtasks.single().isDone)
        assertEquals(listOf("new"), task.tags.map { it.name })
        assertEquals(1, task.postponedCount)
        // The unused "old" tag is cleaned up.
        assertEquals(listOf("new"), repo.observeTags().first().map { it.name })
    }

    @Test
    fun completingARepeatingTaskCreatesTheNextOccurrence() = runTest {
        val id = repo.create(
            TaskDraft(
                "Gym",
                dueDate = today,
                recurrence = Recurrence(RecurrenceFrequency.DAILY),
                subtasks = listOf(SubtaskDraft("Warm up", isDone = true)),
                tags = listOf("health"),
            ),
        )
        val result = repo.complete(id)!!
        assertNotNull(result.nextOccurrenceId)

        val done = repo.observeTask(id).first()!!
        assertEquals(TaskStatus.COMPLETED, done.status)
        assertEquals(time.now(), done.completedAt)

        val next = repo.observeTask(result.nextOccurrenceId!!).first()!!
        assertEquals(TaskStatus.NOT_STARTED, next.status)
        assertEquals(today.plusDays(1), next.dueDate)
        assertEquals(listOf("Warm up"), next.subtasks.map { it.title })
        assertTrue("Subtasks start undone", next.subtasks.none { it.isDone })
        assertEquals(listOf("health"), next.tags.map { it.name })

        // Completing again does nothing.
        assertNull(repo.complete(id))
    }

    @Test
    fun undoCompleteRestoresTaskAndRemovesNextOccurrence() = runTest {
        val id = repo.create(TaskDraft("Water plants", dueDate = today, recurrence = Recurrence(RecurrenceFrequency.WEEKLY)))
        val result = repo.complete(id)!!
        repo.undoComplete(result)

        val tasks = repo.observeTasks().first()
        assertEquals(1, tasks.size)
        assertEquals(TaskStatus.NOT_STARTED, tasks.single().status)
        assertNull(tasks.single().completedAt)
    }

    @Test
    fun duplicateCopiesContentButStartsFresh() = runTest {
        val id = repo.create(TaskDraft("Report", subtasks = listOf(SubtaskDraft("A", true)), tags = listOf("work")))
        repo.complete(id)
        val copyId = repo.duplicate(id)!!
        val copy = repo.observeTask(copyId).first()!!
        assertEquals("Report", copy.title)
        assertEquals(TaskStatus.NOT_STARTED, copy.status)
        assertEquals(listOf(false), copy.subtasks.map { it.isDone })
        assertEquals(listOf("work"), copy.tags.map { it.name })
    }

    @Test
    fun deleteRemovesSubtasksAndUnusedTags() = runTest {
        val keep = repo.create(TaskDraft("Keep", tags = listOf("shared")))
        val gone = repo.create(TaskDraft("Gone", tags = listOf("shared", "only-here"), subtasks = listOf(SubtaskDraft("x"))))
        repo.delete(gone)
        assertEquals(listOf(keep), repo.observeTasks().first().map { it.id })
        assertEquals(listOf("shared"), repo.observeTags().first().map { it.name })
    }

    @Test
    fun deletingACategoryKeepsItsTasks() = runTest {
        val cat = repo.createCategory("Home", null)
        val id = repo.create(TaskDraft("Clean", categoryId = cat))
        repo.deleteCategory(cat)
        assertNull(repo.observeTask(id).first()!!.category)
    }

    @Test
    fun creatingACategoryTwiceReusesIt() = runTest {
        val first = repo.createCategory("Work", null)
        val second = repo.createCategory(" work ", null)
        assertEquals(first, second)
        assertEquals(1, repo.observeCategories().first().size)
    }

    @Test
    fun reopenAndSubtaskToggle() = runTest {
        val id = repo.create(TaskDraft("Read", subtasks = listOf(SubtaskDraft("Ch 1"))))
        repo.complete(id)
        repo.reopen(id)
        val reopened = repo.observeTask(id).first()!!
        assertEquals(TaskStatus.NOT_STARTED, reopened.status)
        assertNull(reopened.completedAt)

        repo.setSubtaskDone(reopened.subtasks.single().id, true)
        assertTrue(repo.observeTask(id).first()!!.subtasks.single().isDone)
    }

    @Test
    fun reopeningACompletedRepeatingTaskDoesNotRunTheSeriesTwice() = runTest {
        val id = repo.create(TaskDraft("Groceries", dueDate = today, recurrence = Recurrence(RecurrenceFrequency.WEEKLY)))
        val nextId = repo.complete(id)!!.nextOccurrenceId!!
        repo.reopen(id)

        // The reopened task is now a one-off; the series continues in the next occurrence.
        assertNull(repo.observeTask(id).first()!!.recurrence)
        assertNotNull(repo.observeTask(nextId).first()!!.recurrence)

        // Completing the reopened one again creates no extra copy.
        assertNull(repo.complete(id)!!.nextOccurrenceId)
        assertEquals(2, repo.observeTasks().first().size)
    }

    @Test
    fun markingDoneThroughAnEditorSaveCreatesTheNextOccurrence() = runTest {
        val id = repo.create(TaskDraft("Run", dueDate = today, recurrence = Recurrence(RecurrenceFrequency.DAILY)))
        val edited = repo.observeTask(id).first()!!.toDraft().copy(title = "Morning run", status = TaskStatus.COMPLETED)
        repo.update(id, edited)

        val tasks = repo.observeTasks().first()
        assertEquals(2, tasks.size)
        val done = tasks.single { it.id == id }
        assertEquals("Morning run", done.title)
        assertEquals(TaskStatus.COMPLETED, done.status)
        assertNotNull(done.completedAt)
        val next = tasks.single { it.id != id }
        assertEquals("Morning run", next.title)
        assertEquals(today.plusDays(1), next.dueDate)
        assertEquals(TaskStatus.NOT_STARTED, next.status)
    }

    @Test
    fun snoozeAndShownReminderAreStored() = runTest {
        val id = repo.create(TaskDraft("Call", dueDate = today, dueTime = LocalTime.of(15, 0), reminderMinutesBefore = 10))
        val until = time.now().plusSeconds(600)
        repo.snooze(id, until)
        repo.markReminderShown(id, time.now())
        val task = repo.observeTask(id).first()!!
        assertEquals(until, task.snoozedUntil)
        assertEquals(time.now(), task.lastReminderAt)
    }

    @Test
    fun editingKeepsASnoozeUnlessTheReminderTimeChanges() = runTest {
        val id = repo.create(TaskDraft("Call", dueDate = today, dueTime = LocalTime.of(15, 0), reminderMinutesBefore = 10))
        val until = time.now().plusSeconds(600)
        repo.snooze(id, until)

        val task = repo.observeTask(id).first()!!
        repo.update(id, task.toDraft().copy(title = "Call mum"))
        assertEquals(until, repo.observeTask(id).first()!!.snoozedUntil)

        repo.update(id, task.toDraft().copy(dueTime = LocalTime.of(16, 0)))
        val moved = repo.observeTask(id).first()!!
        assertNull(moved.snoozedUntil)
    }

    @Test
    fun nextOccurrenceStartsWithFreshReminderState() = runTest {
        val id = repo.create(
            TaskDraft("Pills", dueDate = today, dueTime = LocalTime.of(9, 0), reminderMinutesBefore = 0, recurrence = Recurrence(RecurrenceFrequency.DAILY)),
        )
        repo.markReminderShown(id, time.now())
        repo.snooze(id, time.now().plusSeconds(600))
        val nextId = repo.complete(id)!!.nextOccurrenceId!!
        val next = repo.observeTask(nextId).first()!!
        assertNull(next.snoozedUntil)
        assertNull(next.lastReminderAt)
        assertEquals(0, next.reminderMinutesBefore)
        assertNull(repo.observeTask(id).first()!!.snoozedUntil)
    }

    @Test
    fun reopeningDropsASnooze() = runTest {
        val id = repo.create(TaskDraft("Call", dueDate = today, dueTime = LocalTime.of(15, 0), reminderMinutesBefore = 10))
        repo.snooze(id, time.now().plusSeconds(600))
        repo.setStatus(id, TaskStatus.IN_PROGRESS)
        assertNull(repo.observeTask(id).first()!!.snoozedUntil)
    }

    @Test
    fun applyDueChangesSetsTimesAndUndoRestoresEverything() = runTest {
        val overdue = repo.create(TaskDraft("Overdue", dueDate = today.minusDays(2)))
        val undated = repo.create(TaskDraft("Undated", reminderMinutesBefore = null))
        repo.snooze(overdue, time.now().plusSeconds(60))

        val previous = repo.applyDueChanges(
            listOf(
                DueChange(overdue, today, LocalTime.of(17, 0), reminderMinutesBefore = 10),
                DueChange(undated, today, LocalTime.of(18, 0), reminderMinutesBefore = 10),
            ),
        )
        val planned = repo.observeTask(overdue).first()!!
        assertEquals(today, planned.dueDate)
        assertEquals(LocalTime.of(17, 0), planned.dueTime)
        assertEquals(10, planned.reminderMinutesBefore)
        assertEquals("Moving an overdue task later counts as postponing", 1, planned.postponedCount)
        assertNull(planned.snoozedUntil)
        assertEquals(LocalTime.of(18, 0), repo.observeTask(undated).first()!!.dueTime)

        repo.applyDueChanges(previous)
        val restored = repo.observeTask(overdue).first()!!
        assertEquals(today.minusDays(2), restored.dueDate)
        assertNull(restored.dueTime)
        assertNull(restored.reminderMinutesBefore)
        assertEquals(0, restored.postponedCount)
        val undatedAgain = repo.observeTask(undated).first()!!
        assertNull(undatedAgain.dueDate)
        assertNull(undatedAgain.dueTime)
    }

    @Test
    fun applyDueChangesSkipsDeletedTasks() = runTest {
        val gone = repo.create(TaskDraft("Gone"))
        repo.delete(gone)
        assertTrue(repo.applyDueChanges(listOf(DueChange(gone, today, null, null))).isEmpty())
    }
}
