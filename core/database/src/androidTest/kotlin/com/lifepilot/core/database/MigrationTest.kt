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

    @Test
    fun migrate2To3KeepsTasksAndAddsEmptyReminderState() {
        helper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO tasks (id, title, description, priority, status, created_at, updated_at, " +
                    "due_date, due_minute, reminder_minutes) VALUES (7, 'Dentist', '', 'HIGH', 'NOT_STARTED', 1, 1, 20000, 540, 10)",
            )
            execSQL("INSERT INTO subtasks (task_id, title, is_done, position) VALUES (7, 'Call', 0, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_2_3)

        db.query("SELECT title, due_date, due_minute, reminder_minutes, snoozed_until, last_reminder_at FROM tasks").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals("Dentist", c.getString(0))
            assertEquals(20000L, c.getLong(1))
            assertEquals(540, c.getInt(2))
            assertEquals(10, c.getInt(3))
            assertTrue(c.isNull(4))
            assertTrue(c.isNull(5))
        }
        db.query("SELECT COUNT(*) FROM subtasks WHERE task_id = 7").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    @Test
    fun migrate3To4KeepsTasksAndAddsGoalsHabitsAndFocus() {
        helper.createDatabase(dbName, 3).apply {
            execSQL(
                "INSERT INTO tasks (id, title, description, priority, status, created_at, updated_at, snoozed_until) " +
                    "VALUES (3, 'Thesis draft', '', 'HIGH', 'NOT_STARTED', 1, 1, 99)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 4, true, MIGRATION_3_4)

        db.query("SELECT title, snoozed_until, goal_id FROM tasks").use { c ->
            c.moveToFirst()
            assertEquals("Thesis draft", c.getString(0))
            assertEquals(99L, c.getLong(1))
            assertTrue(c.isNull(2))
        }
        // The new tables work, and deleting a goal keeps its task but clears the link.
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO goals (id, title, description, status, created_at, updated_at) VALUES (1, 'Graduate', '', 'ACTIVE', 1, 1)")
        db.execSQL("INSERT INTO milestones (goal_id, title, is_done, position) VALUES (1, 'Proposal', 0, 0)")
        db.execSQL("UPDATE tasks SET goal_id = 1 WHERE id = 3")
        db.execSQL("INSERT INTO habits (id, title, frequency, created_at) VALUES (1, 'Read', 'DAILY', 1)")
        db.execSQL("INSERT INTO habit_checks (habit_id, date) VALUES (1, 20000)")
        db.execSQL("INSERT INTO focus_sessions (kind, task_id, started_at, planned_minutes) VALUES ('FOCUS', 3, 1, 25)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        db.execSQL("DELETE FROM goals WHERE id = 1")
        db.query("SELECT goal_id FROM tasks WHERE id = 3").use { it.moveToFirst(); assertTrue(it.isNull(0)) }
        db.query("SELECT COUNT(*) FROM milestones").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test
    fun migrate4To5KeepsTasksAndAddsProjectsAndNotes() {
        helper.createDatabase(dbName, 4).apply {
            execSQL("INSERT INTO goals (id, title, description, status, created_at, updated_at) VALUES (1, 'Graduate', '', 'ACTIVE', 1, 1)")
            execSQL(
                "INSERT INTO tasks (id, title, description, priority, status, created_at, updated_at, goal_id) " +
                    "VALUES (4, 'Write chapter', '', 'HIGH', 'NOT_STARTED', 1, 1, 1)",
            )
            execSQL("INSERT INTO categories (id, name, sort_order, created_at) VALUES (2, 'University', 0, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 5, true, MIGRATION_4_5)

        db.query("SELECT title, goal_id, project_id FROM tasks").use { c ->
            c.moveToFirst()
            assertEquals("Write chapter", c.getString(0))
            assertEquals(1L, c.getLong(1))
            assertTrue(c.isNull(2))
        }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO projects (id, name, description, status, created_at, updated_at) VALUES (1, 'Thesis', '', 'ACTIVE', 1, 1)")
        db.execSQL("INSERT INTO project_milestones (project_id, title, is_done, position) VALUES (1, 'Outline', 0, 0)")
        db.execSQL("UPDATE tasks SET project_id = 1 WHERE id = 4")
        db.execSQL("INSERT INTO notes (id, title, body, category_id, task_id, project_id, created_at, updated_at) VALUES (1, 'Idea', 'text', 2, 4, 1, 1, 1)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        // Deleting the project keeps the task (goal link too) and the note; milestones go with it.
        db.execSQL("DELETE FROM projects WHERE id = 1")
        db.query("SELECT project_id, goal_id FROM tasks WHERE id = 4").use {
            it.moveToFirst(); assertTrue(it.isNull(0)); assertEquals(1L, it.getLong(1))
        }
        db.query("SELECT COUNT(*) FROM project_milestones").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        // Deleting the task keeps the note.
        db.execSQL("DELETE FROM tasks WHERE id = 4")
        db.query("SELECT title, task_id, project_id, category_id FROM notes").use {
            it.moveToFirst(); assertEquals("Idea", it.getString(0)); assertTrue(it.isNull(1)); assertTrue(it.isNull(2)); assertEquals(2L, it.getLong(3))
        }
    }

    @Test
    fun migrate5To6KeepsDataAndAddsAssistantTables() {
        helper.createDatabase(dbName, 5).apply {
            execSQL("INSERT INTO projects (id, name, description, status, created_at, updated_at) VALUES (1, 'Thesis', '', 'ACTIVE', 1, 1)")
            execSQL("INSERT INTO notes (id, title, body, project_id, created_at, updated_at) VALUES (1, 'Idea', 'text', 1, 1, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 6, true, MIGRATION_5_6)

        db.query("SELECT title FROM notes").use { it.moveToFirst(); assertEquals("Idea", it.getString(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO memories (text, created_at, updated_at) VALUES ('Studies at SLIIT', 1, 1)")
        db.execSQL("INSERT INTO conversations (id, title, created_at, updated_at) VALUES (1, 'Hello', 1, 1)")
        db.execSQL("INSERT INTO messages (conversation_id, role, text, created_at) VALUES (1, 'user', 'hi', 1)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        // Deleting a conversation deletes its messages; memories are separate.
        db.execSQL("DELETE FROM conversations WHERE id = 1")
        db.query("SELECT COUNT(*) FROM messages").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM memories").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
    }

    @Test
    fun migrate6To7KeepsDataAndAddsMoneyTables() {
        helper.createDatabase(dbName, 6).apply {
            execSQL("INSERT INTO memories (text, created_at, updated_at) VALUES ('Studies at SLIIT', 1, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 7, true, MIGRATION_6_7)

        db.query("SELECT text FROM memories").use { it.moveToFirst(); assertEquals("Studies at SLIIT", it.getString(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO money_categories (id, name, type, monthly_budget, position) VALUES (1, 'Food', 'EXPENSE', 2000000, 0)")
        db.execSQL("INSERT INTO money_entries (type, amount, category_id, note, date, created_at) VALUES ('EXPENSE', 150000, 1, 'Lunch', 20000, 1)")
        db.execSQL("INSERT INTO savings_goals (id, name, target, created_at) VALUES (1, 'Laptop', 25000000, 1)")
        db.execSQL("INSERT INTO savings_deposits (goal_id, amount, date, created_at) VALUES (1, 500000, 20000, 1)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        // Deleting a category keeps its entries; deleting a goal deletes its deposits.
        db.execSQL("DELETE FROM money_categories WHERE id = 1")
        db.query("SELECT amount, category_id FROM money_entries").use {
            it.moveToFirst(); assertEquals(150000L, it.getLong(0)); assertTrue(it.isNull(1))
        }
        db.execSQL("DELETE FROM savings_goals WHERE id = 1")
        db.query("SELECT COUNT(*) FROM savings_deposits").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test
    fun migrate7To8KeepsDataAndAddsLifestyleTables() {
        helper.createDatabase(dbName, 7).apply {
            execSQL("INSERT INTO money_categories (id, name, type, monthly_budget, position) VALUES (1, 'Food', 'EXPENSE', NULL, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 8, true, MIGRATION_7_8)

        db.query("SELECT name FROM money_categories").use { it.moveToFirst(); assertEquals("Food", it.getString(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO water_intake (date, amount_ml, created_at) VALUES (20000, 250, 1)")
        db.execSQL("INSERT INTO exercise_sessions (date, kind, minutes, note, created_at) VALUES (20000, 'WALK', 30, '', 1)")
        db.execSQL("INSERT INTO sleep_logs (date, bedtime_minute, wake_minute, created_at) VALUES (20000, 1380, 420, 1)")
        db.execSQL("INSERT INTO medications (id, name, dose, times, active, created_at) VALUES (1, 'Vitamin D', '1 tablet', '480', 1, 1)")
        db.execSQL("INSERT INTO medication_doses (medication_id, date, minute, taken_at) VALUES (1, 20000, 480, 1)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        // Deleting a medicine deletes its taken doses.
        db.execSQL("DELETE FROM medications WHERE id = 1")
        db.query("SELECT COUNT(*) FROM medication_doses").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test
    fun migrate8To9KeepsDataAndAddsDocumentTables() {
        helper.createDatabase(dbName, 8).apply {
            execSQL("INSERT INTO water_intake (date, amount_ml, created_at) VALUES (20000, 250, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 9, true, MIGRATION_8_9)

        db.query("SELECT amount_ml FROM water_intake").use { it.moveToFirst(); assertEquals(250, it.getInt(0)) }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO documents (id, title, kind, size_bytes, page_count, char_count, added_at) VALUES (1, 'Notes', 'PDF', 100, 2, 50, 1)")
        db.execSQL("INSERT INTO document_chunks (document_id, position, text, page) VALUES (1, 0, 'Hello', 1)")
        db.query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
        // Deleting a document deletes its chunks.
        db.execSQL("DELETE FROM documents WHERE id = 1")
        db.query("SELECT COUNT(*) FROM document_chunks").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test
    fun migrate9To10KeepsMessagesAsTyped() {
        helper.createDatabase(dbName, 9).apply {
            execSQL("INSERT INTO conversations (id, title, created_at, updated_at) VALUES (1, 'Hi', 1, 1)")
            execSQL("INSERT INTO messages (id, conversation_id, role, text, created_at, action_label) VALUES (7, 1, 'user', 'Hello', 1, NULL)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 10, true, MIGRATION_9_10)
        db.query("SELECT id, text, by_voice FROM messages").use { c ->
            assertEquals(1, c.count)
            c.moveToFirst()
            assertEquals(7, c.getInt(0))
            assertEquals("Hello", c.getString(1))
            assertEquals(0, c.getInt(2))
        }
    }

    @Test
    fun migrate1To10InOneGo() {
        helper.createDatabase(dbName, 1).apply {
            insert("tasks", SQLiteDatabase.CONFLICT_ABORT, v1Task(1, "Old task", null, hasTime = false))
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 10, true, *ALL_MIGRATIONS)
        db.query("SELECT title FROM tasks").use { c ->
            c.moveToFirst()
            assertEquals("Old task", c.getString(0))
        }
    }

    @Test
    fun migrate1To4InOneGo() {
        helper.createDatabase(dbName, 1).apply {
            insert("tasks", SQLiteDatabase.CONFLICT_ABORT, v1Task(1, "Old task", null, hasTime = false))
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 4, true, MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
        db.query("SELECT title FROM tasks").use { c ->
            c.moveToFirst()
            assertEquals("Old task", c.getString(0))
        }
    }

    @Test
    fun migrate1To3InOneGo() {
        helper.createDatabase(dbName, 1).apply {
            insert("tasks", SQLiteDatabase.CONFLICT_ABORT, v1Task(1, "Old task", null, hasTime = false))
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName, 3, true, MIGRATION_1_2, MIGRATION_2_3)
        db.query("SELECT title FROM tasks").use { c ->
            c.moveToFirst()
            assertEquals("Old task", c.getString(0))
        }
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
