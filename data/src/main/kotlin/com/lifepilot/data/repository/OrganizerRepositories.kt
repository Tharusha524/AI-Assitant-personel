package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.NoteDao
import com.lifepilot.core.database.dao.ProjectDao
import com.lifepilot.core.database.entity.NoteEntity
import com.lifepilot.core.database.entity.NoteWithCategory
import com.lifepilot.core.database.entity.ProjectEntity
import com.lifepilot.core.database.entity.ProjectMilestoneEntity
import com.lifepilot.core.database.entity.ProjectWithMilestones
import com.lifepilot.domain.model.InvalidNoteException
import com.lifepilot.domain.model.InvalidProjectException
import com.lifepilot.domain.model.Milestone
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.ProjectDraft
import com.lifepilot.domain.model.ProjectStatus
import com.lifepilot.domain.repository.NoteRepository
import com.lifepilot.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

// ---------------------------------------------------------------- Projects

internal class DefaultProjectRepository @Inject constructor(
    private val dao: ProjectDao,
    private val time: TimeSource,
) : ProjectRepository {

    override fun observeProjects(): Flow<List<Project>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeProject(id: Long): Flow<Project?> = dao.observe(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun create(draft: ProjectDraft): Long {
        val clean = draft.checked()
        val now = now()
        return dao.insertWithMilestones(
            clean.toEntity(ProjectEntity(name = "", status = "", createdAt = now, updatedAt = now), now),
            clean.milestoneEntities(),
        )
    }

    override suspend fun update(id: Long, draft: ProjectDraft) {
        val clean = draft.checked()
        val existing = dao.getById(id) ?: throw NoSuchElementException("Project $id not found")
        dao.updateWithMilestones(clean.toEntity(existing, now()), clean.milestoneEntities())
    }

    override suspend fun setStatus(id: Long, status: ProjectStatus) {
        val existing = dao.getById(id) ?: return
        dao.update(existing.withStatus(status, now()))
    }

    override suspend fun setMilestoneDone(milestoneId: Long, done: Boolean) = dao.setMilestoneDone(milestoneId, done)

    override suspend fun delete(id: Long) = dao.deleteById(id)

    private fun ProjectDraft.checked(): ProjectDraft {
        val clean = normalized()
        val errors = clean.validate()
        if (errors.isNotEmpty()) throw InvalidProjectException(errors)
        return clean
    }

    private fun ProjectDraft.toEntity(base: ProjectEntity, now: Long) = base.copy(
        name = name,
        description = description,
        startDate = startDate?.toEpochDay(),
        deadline = deadline?.toEpochDay(),
        colorArgb = colorArgb,
    ).withStatus(status, now)

    private fun ProjectDraft.milestoneEntities() =
        milestones.map { ProjectMilestoneEntity(title = it.title, targetDate = it.targetDate?.toEpochDay(), isDone = it.isDone) }

    /** Keeps the first completion time while the project stays completed. */
    private fun ProjectEntity.withStatus(status: ProjectStatus, now: Long) = copy(
        status = status.name,
        completedAt = if (status == ProjectStatus.COMPLETED) completedAt ?: now else null,
        updatedAt = now,
    )

    private fun now() = time.now().toEpochMilli()
}

internal fun ProjectWithMilestones.toDomain() = Project(
    id = project.id,
    name = project.name,
    description = project.description,
    startDate = project.startDate?.let(LocalDate::ofEpochDay),
    deadline = project.deadline?.let(LocalDate::ofEpochDay),
    status = enumOr(project.status, ProjectStatus.ACTIVE),
    colorArgb = project.colorArgb,
    createdAt = Instant.ofEpochMilli(project.createdAt),
    completedAt = project.completedAt?.let(Instant::ofEpochMilli),
    milestones = milestones.sortedBy { it.position }.map {
        Milestone(it.id, it.title, it.targetDate?.let(LocalDate::ofEpochDay), it.isDone)
    },
)

// ---------------------------------------------------------------- Notes

internal class DefaultNoteRepository @Inject constructor(
    private val dao: NoteDao,
    private val time: TimeSource,
) : NoteRepository {

    override fun observeNotes(): Flow<List<Note>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeNote(id: Long): Flow<Note?> = dao.observe(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun create(draft: NoteDraft): Long {
        val clean = draft.checked()
        val now = time.now().toEpochMilli()
        return dao.insert(clean.toEntity(NoteEntity(createdAt = now, updatedAt = now)))
    }

    override suspend fun update(id: Long, draft: NoteDraft) {
        val clean = draft.checked()
        val existing = dao.getById(id) ?: throw NoSuchElementException("Note $id not found")
        val updated = clean.toEntity(existing)
        // Saving without changes keeps the note where it was in the list.
        if (updated != existing) dao.update(updated.copy(updatedAt = time.now().toEpochMilli()))
    }

    override suspend fun setPinned(id: Long, pinned: Boolean) = dao.setPinned(id, pinned)

    override suspend fun delete(id: Long) = dao.deleteById(id)

    private fun NoteDraft.checked(): NoteDraft {
        val clean = normalized()
        val errors = clean.validate()
        if (errors.isNotEmpty()) throw InvalidNoteException(errors)
        return clean
    }

    private fun NoteDraft.toEntity(base: NoteEntity) =
        base.copy(title = title, body = body, categoryId = categoryId, taskId = taskId, projectId = projectId, pinned = pinned)
}

internal fun NoteWithCategory.toDomain() = Note(
    id = note.id,
    title = note.title,
    body = note.body,
    category = category?.toDomain(),
    taskId = note.taskId,
    projectId = note.projectId,
    pinned = note.pinned,
    createdAt = Instant.ofEpochMilli(note.createdAt),
    updatedAt = Instant.ofEpochMilli(note.updatedAt),
)
