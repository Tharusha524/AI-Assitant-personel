package com.lifepilot.domain.repository

import com.lifepilot.domain.model.AppLockSettings
import com.lifepilot.domain.model.LockTimeout
import com.lifepilot.domain.model.Note
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.PinCheck
import com.lifepilot.domain.model.PinPolicy
import com.lifepilot.domain.model.Project
import com.lifepilot.domain.model.ProjectDraft
import com.lifepilot.domain.model.ProjectStatus
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {
    fun observeProjects(): Flow<List<Project>>
    fun observeProject(id: Long): Flow<Project?>
    suspend fun create(draft: ProjectDraft): Long
    suspend fun update(id: Long, draft: ProjectDraft)
    suspend fun setStatus(id: Long, status: ProjectStatus)
    suspend fun setMilestoneDone(milestoneId: Long, done: Boolean)

    /** Its tasks and notes are kept; they just lose the link. */
    suspend fun delete(id: Long)
}

interface NoteRepository {
    fun observeNotes(): Flow<List<Note>>
    fun observeNote(id: Long): Flow<Note?>
    suspend fun create(draft: NoteDraft): Long
    suspend fun update(id: Long, draft: NoteDraft)
    suspend fun setPinned(id: Long, pinned: Boolean)
    suspend fun delete(id: Long)
}

/** The optional app lock. The PIN is never stored, only a salted, slow hash of it. */
interface AppLockRepository {
    val settings: Flow<AppLockSettings>

    /** Turns the lock on with a new PIN (or changes the PIN). The PIN must pass [PinPolicy.isValid]. */
    suspend fun setPin(pin: CharArray)

    suspend fun checkPin(pin: CharArray): PinCheck

    /** A successful fingerprint or face unlock: clears the wrong-PIN count. */
    suspend fun unlockedByBiometric()

    suspend fun setBiometric(enabled: Boolean)
    suspend fun setTimeout(timeout: LockTimeout)

    /** Turns the lock off and forgets the PIN. */
    suspend fun disable()
}
