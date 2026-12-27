package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.lifestyle.ExerciseKind
import com.lifepilot.domain.lifestyle.InvalidMedicationException
import com.lifepilot.domain.lifestyle.MedicationDraft
import com.lifepilot.domain.lifestyle.MedicationError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class LifestyleRepositoryTest {
    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 27)
    private val clock = object : TimeSource {
        override fun now(): Instant = today.atTime(10, 0).atZone(zone).toInstant()
        override fun zone(): ZoneId = zone
    }
    private lateinit var db: LifePilotDatabase
    private lateinit var repo: DefaultLifestyleRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java).build()
        repo = DefaultLifestyleRepository(db.lifestyleDao(), clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun waterExerciseAndSleepAreStoredByDate() = runTest {
        val glass = repo.addWater(250, today)
        repo.addWater(500, today.minusDays(1))
        assertEquals(listOf(250), repo.observeWater(today, today).first().map { it.amountMl })
        repo.deleteWater(glass)
        assertTrue(repo.observeWater(today, today).first().isEmpty())

        repo.addExercise(ExerciseKind.WALK, 30, " evening ", today)
        assertEquals("evening", repo.observeExercise(today, today).first().single().note)

        repo.saveSleep(today, LocalTime.of(23, 0), LocalTime.of(6, 30))
        repo.saveSleep(today, LocalTime.of(23, 30), LocalTime.of(7, 0)) // replaces the first
        val night = repo.observeSleep(today, today).first().single()
        assertEquals(450, night.minutes)
    }

    @Test
    fun medicinesKeepTheirTimesAndDoses() = runTest {
        val id = repo.addMedication(MedicationDraft("Vitamin D", "1 tablet", listOf(LocalTime.of(20, 0), LocalTime.of(8, 0))))
        val med = repo.observeMedication(id).first()!!
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), med.times)

        repo.markTaken(id, today, LocalTime.of(8, 0))
        repo.markTaken(id, today, LocalTime.of(8, 0)) // twice keeps one
        assertEquals(1, repo.observeDoses(today, today).first().size)
        repo.unmarkTaken(id, today, LocalTime.of(8, 0))
        assertTrue(repo.observeDoses(today, today).first().isEmpty())

        repo.markTaken(id, today, LocalTime.of(20, 0))
        repo.deleteMedication(id)
        assertTrue(repo.observeDoses(today, today).first().isEmpty())

        try {
            repo.addMedication(MedicationDraft(" ", "", emptyList()))
            fail("Expected refusal")
        } catch (e: InvalidMedicationException) {
            assertTrue(MedicationError.NAME_BLANK in e.errors)
        }
    }
}
