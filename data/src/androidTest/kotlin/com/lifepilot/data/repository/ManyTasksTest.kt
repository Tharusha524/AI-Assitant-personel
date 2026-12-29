package com.lifepilot.data.repository

import android.os.SystemClock
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.FixedTimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.model.TaskDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/** Years of use: is the whole task list still read quickly? In memory, in the test app only. */
@RunWith(AndroidJUnit4::class)
class ManyTasksTest {
    @Test
    fun threeThousandTasksAreReadQuickly() = runBlocking {
        val zone = ZoneId.of("Asia/Colombo")
        val today = LocalDate.of(2026, 12, 25)
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java).build()
        try {
            val repo = DefaultTaskRepository(db.taskDao(), db.categoryDao(), FixedTimeSource(today.atTime(10, 0).atZone(zone).toInstant(), zone))
            repeat(COUNT) { repo.create(TaskDraft(title = "Task $it", dueDate = today.minusDays((it % 900).toLong()), tags = listOf("tag${it % 10}"))) }
            val times = List(5) {
                val started = SystemClock.elapsedRealtime()
                assertEquals(COUNT, repo.observeTasks().first().size)
                SystemClock.elapsedRealtime() - started
            }
            Log.i("ManyTasks", "$COUNT tasks read in $times ms")
            assertTrue("took $times ms", times.min() < 2_000)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val COUNT = 3_000
    }
}
