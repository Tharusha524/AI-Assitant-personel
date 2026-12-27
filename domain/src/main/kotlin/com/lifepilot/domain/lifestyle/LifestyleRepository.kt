package com.lifepilot.domain.lifestyle

import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Water, exercise, sleep and medicines. Dates are in the user's own time zone. */
interface LifestyleRepository {
    /** Drinks dated [from]..[to], oldest first. */
    fun observeWater(from: LocalDate, to: LocalDate): Flow<List<WaterDrink>>
    suspend fun addWater(amountMl: Int, date: LocalDate): Long
    suspend fun deleteWater(id: Long)

    /** Sessions dated [from]..[to], newest first. */
    fun observeExercise(from: LocalDate, to: LocalDate): Flow<List<ExerciseSession>>
    suspend fun addExercise(kind: ExerciseKind, minutes: Int, note: String, date: LocalDate): Long
    suspend fun deleteExercise(id: Long)

    /** Nights dated [from]..[to], newest first. */
    fun observeSleep(from: LocalDate, to: LocalDate): Flow<List<SleepLog>>

    /** One night per date: saving again replaces it. */
    suspend fun saveSleep(date: LocalDate, bedtime: LocalTime, wakeTime: LocalTime)
    suspend fun deleteSleep(id: Long)

    fun observeMedications(): Flow<List<Medication>>
    fun observeMedication(id: Long): Flow<Medication?>

    /** Refuses an invalid draft with [InvalidMedicationException]. */
    suspend fun addMedication(draft: MedicationDraft): Long
    suspend fun updateMedication(id: Long, draft: MedicationDraft)

    /** Deletes its taken doses too. */
    suspend fun deleteMedication(id: Long)

    fun observeDoses(from: LocalDate, to: LocalDate): Flow<List<MedicationDose>>

    /** Marking twice keeps one record. */
    suspend fun markTaken(medicationId: Long, date: LocalDate, time: LocalTime)
    suspend fun unmarkTaken(medicationId: Long, date: LocalDate, time: LocalTime)
    suspend fun markReminderShown(medicationId: Long, at: Instant)
}
