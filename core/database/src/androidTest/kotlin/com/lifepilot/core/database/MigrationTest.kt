package com.lifepilot.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LifePilotDatabase::class.java,
    )

    @Test
    fun migrate1To2KeepsEveryTaskAndConvertsDueDates() {
        val zone = ZoneId.systemDefault()
        val dueLocal = LocalDateTime.of(2027, 3, 14, 16, 45)
        val dueMillis = dueLocal.atZone(zone).toInstant().toEpochMilli()
        val dateOnlyMillis = LocalDateTime.of(2027, 5, 1, 0, 0).atZone(zone).toInstant().toEpochMilli()

        helper.createDatabase(dbName, 1).apply {
            insert("categories", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("id", 1); put("name", "University"); put("sort_order", 0); put("created_at", 1L)
            })
            insert("tasks", SQLiteDatabase.CONFLICT_ABORT, v1Task(1, "Timed", dueMillis, hasTime = true, categoryId = 1))
            insert("tasks", SQLiteDatabase.CONFLICT_ABORT, v1Task(2, "Date only", dateOnlyMillis, hasTime = false))
            insert("tasks", SQLiteDatabase.CONFLICT_ABORT, v1Task(3, "No date", null, hasTime = false))
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2)

        db.query("SELECT id, title, category_id, due_date, due_minute, recurrence_interval, postponed_count FROM tasks ORDER BY id").use { c ->
            assertEquals(3, c.count)

            c.moveToNext()
            assertEquals("Timed", c.getString(1))
            assertEquals(1L, c.getLong(2))
            assertEquals(dueLocal.toLocalDate().toEpochDay(), c.getLong(3))
            assertEquals(16 * 60 + 45, c.getInt(4))
            assertEquals(1, c.getInt(5))
            assertEquals(0, c.getInt(6))

            c.moveToNext()
            assertEquals("Date only", c.getString(1))
            assertEquals(Instant.ofEpochMilli(dateOnlyMillis).atZone(zone).toLocalDate().toEpochDay(), c.getLong(3))
            assertTrue(c.isNull(4))

            c.moveToNext()
            assertEquals("No date", c.getString(1))
            assertTrue(c.isNull(3))
            assertTrue(c.isNull(4))
        }

        // New tables exist and foreign keys work.
        db.execSQL("INSERT INTO subtasks (task_id, title, is_done, position) VALUES (1, 'Step', 0, 0)")
        db.execSQL("INSERT INTO tags (name) VALUES ('exam')")
        db.execSQL("INSERT INTO task_tags (task_id, tag_id) VALUES (1, 1)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
    }

    private fun v1Task(id: Long, title: String, dueAt: Long?, hasTime: Boolean, categoryId: Long? = null) =
        ContentValues().apply {
            put("id", id)
            put("title", title)
            put("description", "")
            if (categoryId != null) put("category_id", categoryId) else putNull("category_id")
            put("priority", "MEDIUM")
            put("status", "NOT_STARTED")
            put("created_at", 1_000L)
            put("updated_at", 1_000L)
            if (dueAt != null) put("due_at", dueAt) else putNull("due_at")
            put("due_has_time", if (hasTime) 1 else 0)
        }
}
