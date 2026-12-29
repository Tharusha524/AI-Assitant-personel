package com.lifepilot.data.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.DatabaseSnapshot
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.core.datastore.UserPreferencesDataSource
import com.lifepilot.data.repository.DefaultGoalRepository
import com.lifepilot.data.repository.DefaultHabitRepository
import com.lifepilot.data.repository.DefaultNoteRepository
import com.lifepilot.data.repository.DefaultProjectRepository
import com.lifepilot.data.repository.DefaultTaskRepository
import com.lifepilot.domain.knowledge.MeaningIndex
import com.lifepilot.domain.knowledge.TextEmbedder
import com.lifepilot.domain.knowledge.VectorStore
import com.lifepilot.domain.model.AppLockSettings
import com.lifepilot.domain.model.GoalDraft
import com.lifepilot.domain.model.HabitDraft
import com.lifepilot.domain.model.LockTimeout
import com.lifepilot.domain.model.MilestoneDraft
import com.lifepilot.domain.model.NoteDraft
import com.lifepilot.domain.model.PinCheck
import com.lifepilot.domain.model.ProjectDraft
import com.lifepilot.domain.model.SubtaskDraft
import com.lifepilot.domain.model.TaskDraft
import com.lifepilot.domain.model.ThemeMode
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.domain.repository.BackupError
import com.lifepilot.domain.repository.BackupException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private class FixedClock(private val instant: Instant) : TimeSource {
    override fun now(): Instant = instant
    override fun zone(): ZoneId = ZoneId.of("Asia/Colombo")
}

/** The app lock is not part of backups; these tests only need a stand-in. */
private object NoEmbedder : TextEmbedder {
    override suspend fun modelId(): String? = null
    override suspend fun passage(text: String): FloatArray? = null
    override suspend fun query(text: String): FloatArray? = null
}

private class CountingStore : VectorStore {
    var cleared = 0
    override suspend fun load(modelId: String) = emptyMap<String, FloatArray>()
    override suspend fun save(modelId: String, vectors: Map<String, FloatArray>) = Unit
    override suspend fun clear() { cleared++ }
}

private object NoLock : AppLockRepository {
    override val settings = flowOf(AppLockSettings())
    override suspend fun setPin(pin: CharArray) = Unit
    override suspend fun checkPin(pin: CharArray): PinCheck = PinCheck.Correct
    override suspend fun unlockedByBiometric() = Unit
    override suspend fun setBiometric(enabled: Boolean) = Unit
    override suspend fun setTimeout(timeout: LockTimeout) = Unit
    override suspend fun disable() = Unit
}

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FixedClock(Instant.parse("2026-12-26T04:30:00Z"))
    private val today = LocalDate.of(2026, 12, 26)
    private val prefsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val prefsFile = File(context.filesDir, "backup-test.preferences_pb")

    private lateinit var db: LifePilotDatabase
    private lateinit var prefs: UserPreferencesDataSource
    private val vectors = CountingStore()
    private lateinit var backup: DefaultBackupRepository
    private lateinit var tasks: DefaultTaskRepository
    private lateinit var notes: DefaultNoteRepository

    @Before
    fun setUp() {
        prefsFile.delete()
        db = Room.inMemoryDatabaseBuilder(context, LifePilotDatabase::class.java).build()
        prefs = UserPreferencesDataSource(PreferenceDataStoreFactory.create(scope = prefsScope, produceFile = { prefsFile }))
        backup = DefaultBackupRepository(DatabaseSnapshot(db), prefs, clock, context, NoLock, MeaningIndex(NoEmbedder, vectors))
        tasks = DefaultTaskRepository(db.taskDao(), db.categoryDao(), clock)
        notes = DefaultNoteRepository(db.noteDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
        prefsScope.cancel()
        prefsFile.delete()
    }

    private suspend fun fillWithData() {
        val categoryId = tasks.createCategory("University", null)
        val goalId = DefaultGoalRepository(db.goalDao(), clock).create(GoalDraft("Graduate", milestones = listOf(MilestoneDraft("Pass exams"))))
        val projectId = DefaultProjectRepository(db.projectDao(), clock)
            .create(ProjectDraft("Thesis", deadline = today.plusMonths(3), milestones = listOf(MilestoneDraft("Outline"))))
        val taskId = tasks.create(
            TaskDraft(
                title = "Write intro", categoryId = categoryId, goalId = goalId, projectId = projectId,
                subtasks = listOf(SubtaskDraft("Read papers")), tags = listOf("writing"), dueDate = today,
            ),
        )
        DefaultHabitRepository(db.habitDao(), clock).create(HabitDraft("Read"))
        notes.create(NoteDraft(title = "Idea", body = "Line one\nLine \"two\" ✓", categoryId = categoryId, taskId = taskId, projectId = projectId))
        prefs.update { it.copy(themeMode = ThemeMode.DARK, focusMinutes = 45) }
    }

    @Test
    fun exportThenRestoreGivesBackEverything() = runTest {
        fillWithData()
        val before = DatabaseSnapshot(db).read()
        val bytes = backup.export(password = null)

        backup.deleteAllData()
        assertTrue(tasks.observeTasks().first().isEmpty())
        assertEquals(ThemeMode.SYSTEM, prefs.preferences.first().themeMode)

        val opened = backup.open(bytes, password = null)
        backup.restore(opened)
        val info = opened.info
        assertFalse(info.encrypted)
        assertEquals(1, info.counts["tasks"])
        assertEquals(1, info.counts["notes"])
        assertEquals(before, DatabaseSnapshot(db).read())
        val task = tasks.observeTasks().first().single()
        assertEquals(listOf("Read papers"), task.subtasks.map { it.title })
        assertEquals(listOf("writing"), task.tags.map { it.name })
        assertEquals("Line one\nLine \"two\" ✓", notes.observeNotes().first().single().body)
        assertEquals(ThemeMode.DARK, prefs.preferences.first().themeMode)
        assertEquals(45, prefs.preferences.first().focusMinutes)
    }

    @Test
    fun encryptedBackupRestoresOnlyWithThePassword() = runTest {
        fillWithData()
        val bytes = backup.export("study hard 2026".toCharArray())
        assertFalse(bytes.toString(Charsets.UTF_8).contains("Write intro"))
        try {
            backup.open(bytes, null)
            fail("expected PASSWORD_NEEDED")
        } catch (e: BackupException) {
            assertEquals(BackupError.PASSWORD_NEEDED, e.error)
        }
        val opened = backup.open(bytes, "study hard 2026".toCharArray())
        assertTrue(opened.info.encrypted)
        assertEquals(1, opened.info.counts["projects"])
        backup.deleteAllData()
        backup.restore(opened)
        assertEquals("Write intro", tasks.observeTasks().first().single().title)
    }

    @Test
    fun brokenBackupChangesNothing() = runTest {
        fillWithData()
        val good = backup.export(null).toString(Charsets.UTF_8)
        // A note pointing to a task that is not in the file.
        val badLink = BackupCodec().encode(
            BackupPayload.fromJson(BackupCodec().decode(good.toByteArray(), null)).let { p ->
                p.copy(
                    tables = p.tables.map { t ->
                        if (t.name != "notes") t else {
                            val i = t.columns.indexOf("task_id")
                            t.copy(rows = t.rows.map { row -> row.toMutableList().also { it[i] = 999L } })
                        }
                    },
                )
            }.toJson(),
            null,
        )
        tasks.create(TaskDraft(title = "Added after the backup"))
        try {
            backup.restore(backup.open(badLink, null))
            fail("expected INVALID_DATA")
        } catch (e: BackupException) {
            assertEquals(BackupError.INVALID_DATA, e.error)
        }
        // The failed restore rolled back: today's data is untouched.
        assertEquals(setOf("Write intro", "Added after the backup"), tasks.observeTasks().first().map { it.title }.toSet())

        val unknownTable = good.replace("\"notes\":{", "\"secrets\":{")
        try {
            backup.restore(backup.open(unknownTable.toByteArray(), null))
            fail("expected INVALID_DATA")
        } catch (e: BackupException) {
            assertEquals(BackupError.INVALID_DATA, e.error)
        }
        assertEquals(2, tasks.observeTasks().first().size)
    }

    @Test
    fun newerSchemaIsRefused() = runTest {
        val bytes = backup.export(null).toString(Charsets.UTF_8)
            .replace(Regex("\"schemaVersion\":\\d+"), "\"schemaVersion\":99")
        assertTrue(bytes.contains("\"schemaVersion\":99"))
        try {
            backup.open(bytes.toByteArray(), null)
            fail("expected TOO_NEW")
        } catch (e: BackupException) {
            assertEquals(BackupError.TOO_NEW, e.error)
        }
    }

    @Test
    fun deleteAllDataEmptiesEveryTableAndResetsSettings() = runTest {
        fillWithData()
        backup.deleteAllData()
        assertEquals("search numbers must go too", 1, vectors.cleared)
        assertTrue(DatabaseSnapshot(db).read().all { it.rows.isEmpty() })
        assertFalse(prefs.preferences.first().onboardingCompleted)
        assertEquals(25, prefs.preferences.first().focusMinutes)
        // New rows get fresh ids.
        assertEquals(1L, tasks.create(TaskDraft(title = "Fresh start")))
    }
}
