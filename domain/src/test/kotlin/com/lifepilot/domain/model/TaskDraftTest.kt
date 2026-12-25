package com.lifepilot.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TaskDraftTest {

    @Test
    fun simpleDraftIsValid() {
        assertTrue(TaskDraft(title = "Buy milk").validate().isEmpty())
    }

    @Test
    fun normalizeTrimsAndCleans() {
        val draft = TaskDraft(
            title = "  Study  ",
            subtasks = listOf(SubtaskDraft(" Read ch. 1 "), SubtaskDraft("   ")),
            tags = listOf("Uni", " uni ", "", "exam"),
        ).normalized()
        assertEquals("Study", draft.title)
        assertEquals(listOf(SubtaskDraft("Read ch. 1")), draft.subtasks)
        assertEquals(listOf("Uni", "exam"), draft.tags)
    }

    @Test
    fun blankTitleIsRejected() {
        assertEquals(listOf(TaskDraftError.TITLE_BLANK), TaskDraft(title = "   ").normalized().validate())
    }

    @Test
    fun tooLongTitleIsRejected() {
        val errors = TaskDraft(title = "x".repeat(TaskDraft.MAX_TITLE + 1)).validate()
        assertEquals(listOf(TaskDraftError.TITLE_TOO_LONG), errors)
    }

    @Test
    fun timeAndReminderAndRepeatNeedADate() {
        val errors = TaskDraft(
            title = "T",
            dueTime = LocalTime.NOON,
            reminderMinutesBefore = 10,
            recurrence = Recurrence(RecurrenceFrequency.DAILY),
        ).validate()
        assertEquals(
            listOf(
                TaskDraftError.TIME_WITHOUT_DATE,
                TaskDraftError.REMINDER_WITHOUT_DATE,
                TaskDraftError.RECURRENCE_WITHOUT_DATE,
            ),
            errors,
        )
    }

    @Test
    fun estimateMustBeBetweenOneMinuteAndOneDay() {
        assertEquals(listOf(TaskDraftError.ESTIMATE_OUT_OF_RANGE), TaskDraft("T", estimatedMinutes = 0).validate())
        assertEquals(listOf(TaskDraftError.ESTIMATE_OUT_OF_RANGE), TaskDraft("T", estimatedMinutes = 1441).validate())
        assertTrue(TaskDraft("T", estimatedMinutes = 1440).validate().isEmpty())
    }

    @Test
    fun invalidRepeatIsRejected() {
        val draft = TaskDraft(
            title = "T",
            dueDate = LocalDate.of(2026, 12, 25),
            recurrence = Recurrence(RecurrenceFrequency.DAILY, interval = 0),
        )
        assertEquals(listOf(TaskDraftError.RECURRENCE_INVALID), draft.validate())
    }

    @Test
    fun listLimits() {
        val draft = TaskDraft(
            title = "T",
            subtasks = List(TaskDraft.MAX_SUBTASKS + 1) { SubtaskDraft("s$it") },
            tags = List(TaskDraft.MAX_TAGS + 1) { "t$it" } + "x".repeat(TaskDraft.MAX_TAG + 1),
        )
        assertEquals(
            listOf(TaskDraftError.TOO_MANY_SUBTASKS, TaskDraftError.TOO_MANY_TAGS, TaskDraftError.TAG_TOO_LONG),
            draft.validate(),
        )
    }
}
