package com.lifepilot.domain.model

import java.time.Instant

/**
 * A short note. It may have a category (the same categories tasks use) and may be linked to one
 * task and one project.
 */
data class Note(
    val id: Long,
    val title: String,
    val body: String,
    val category: Category?,
    val taskId: Long?,
    val projectId: Long?,
    val pinned: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    /** The title, or the first line of the text for a quick note without one. */
    val displayTitle: String get() = title.ifBlank { body.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty() }

    fun toDraft() = NoteDraft(title, body, category?.id, taskId, projectId, pinned)
}

data class NoteDraft(
    val title: String = "",
    val body: String = "",
    val categoryId: Long? = null,
    val taskId: Long? = null,
    val projectId: Long? = null,
    val pinned: Boolean = false,
) {
    fun normalized(): NoteDraft = copy(title = title.trim(), body = body.trimEnd())

    fun validate(): List<NoteDraftError> = buildList {
        if (title.isBlank() && body.isBlank()) add(NoteDraftError.EMPTY)
        if (title.length > TaskDraft.MAX_TITLE) add(NoteDraftError.TITLE_TOO_LONG)
        if (body.length > MAX_BODY) add(NoteDraftError.BODY_TOO_LONG)
    }

    companion object {
        const val MAX_BODY = 20_000
    }
}

enum class NoteDraftError { EMPTY, TITLE_TOO_LONG, BODY_TOO_LONG }

class InvalidNoteException(val errors: List<NoteDraftError>) : IllegalArgumentException("Invalid note: $errors")

/** Search and filters for the notes list. Pinned notes first, then the most recently changed. */
data class NoteQuery(
    val text: String = "",
    val categoryId: Long? = null,
    val projectId: Long? = null,
) {
    fun apply(notes: List<Note>): List<Note> {
        val words = text.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return notes
            .filter { categoryId == null || it.category?.id == categoryId }
            .filter { projectId == null || it.projectId == projectId }
            .filter { note ->
                val haystack = (note.title + "\n" + note.body + "\n" + (note.category?.name ?: "")).lowercase()
                words.all { it in haystack }
            }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
    }
}
