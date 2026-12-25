package com.lifepilot.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.database.entity.CategoryEntity
import com.lifepilot.core.database.entity.TaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskDaoTest {

    private lateinit var db: LifePilotDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LifePilotDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun task(title: String, status: String = "NOT_STARTED", categoryId: Long? = null) =
        TaskEntity(
            title = title,
            priority = "MEDIUM",
            status = status,
            categoryId = categoryId,
            createdAt = 1_000L,
            updatedAt = 1_000L,
        )

    @Test
    fun insertedTaskCanBeReadBack() = runTest {
        val id = db.taskDao().insert(task("Write report"))
        val stored = db.taskDao().observeById(id).first()
        assertNotNull(stored)
        assertEquals("Write report", stored!!.title)
    }

    @Test
    fun deletingCategoryKeepsTaskAndClearsItsCategory() = runTest {
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "University", createdAt = 1L))
        val taskId = db.taskDao().insert(task("Lab work", categoryId = categoryId))

        db.categoryDao().deleteById(categoryId)

        val stored = db.taskDao().observeById(taskId).first()
        assertNotNull("Task must survive category deletion", stored)
        assertNull(stored!!.categoryId)
    }

    @Test
    fun openCountIgnoresCompletedAndCancelled() = runTest {
        db.taskDao().insert(task("A"))
        db.taskDao().insert(task("B", status = "IN_PROGRESS"))
        db.taskDao().insert(task("C", status = "COMPLETED"))
        db.taskDao().insert(task("D", status = "CANCELLED"))
        assertEquals(2, db.taskDao().observeOpenCount().first())
    }

    @Test
    fun deleteRemovesOnlyThatTask() = runTest {
        val keep = db.taskDao().insert(task("Keep"))
        val remove = db.taskDao().insert(task("Remove"))
        db.taskDao().deleteById(remove)
        assertEquals(listOf(keep), db.taskDao().observeAll().first().map { it.id })
    }
}
