package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lifepilot.core.database.entity.ExerciseSessionEntity
import com.lifepilot.core.database.entity.MedicationDoseEntity
import com.lifepilot.core.database.entity.MedicationEntity
import com.lifepilot.core.database.entity.SleepLogEntity
import com.lifepilot.core.database.entity.WaterIntakeEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LifestyleDao {
    @Query("SELECT * FROM water_intake WHERE date BETWEEN :fromDay AND :toDay ORDER BY created_at")
    abstract fun observeWater(fromDay: Long, toDay: Long): Flow<List<WaterIntakeEntity>>

    @Insert
    abstract suspend fun insertWater(row: WaterIntakeEntity): Long

    @Query("DELETE FROM water_intake WHERE id = :id")
    abstract suspend fun deleteWater(id: Long)

    @Query("SELECT * FROM exercise_sessions WHERE date BETWEEN :fromDay AND :toDay ORDER BY date DESC, created_at DESC")
    abstract fun observeExercise(fromDay: Long, toDay: Long): Flow<List<ExerciseSessionEntity>>

    @Insert
    abstract suspend fun insertExercise(row: ExerciseSessionEntity): Long

    @Query("DELETE FROM exercise_sessions WHERE id = :id")
    abstract suspend fun deleteExercise(id: Long)

    @Query("SELECT * FROM sleep_logs WHERE date BETWEEN :fromDay AND :toDay ORDER BY date DESC")
    abstract fun observeSleep(fromDay: Long, toDay: Long): Flow<List<SleepLogEntity>>

    @Query("DELETE FROM sleep_logs WHERE date = :day")
    abstract suspend fun deleteSleepOn(day: Long)

    @Insert
    abstract suspend fun insertSleep(row: SleepLogEntity): Long

    @Transaction
    open suspend fun replaceSleep(row: SleepLogEntity) {
        deleteSleepOn(row.date)
        insertSleep(row)
    }

    @Query("DELETE FROM sleep_logs WHERE id = :id")
    abstract suspend fun deleteSleep(id: Long)

    @Query("SELECT * FROM medications ORDER BY active DESC, name COLLATE NOCASE")
    abstract fun observeMedications(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medications WHERE id = :id")
    abstract fun observeMedication(id: Long): Flow<MedicationEntity?>

    @Query("SELECT * FROM medications WHERE id = :id")
    abstract suspend fun getMedication(id: Long): MedicationEntity?

    @Insert
    abstract suspend fun insertMedication(row: MedicationEntity): Long

    @Update
    abstract suspend fun updateMedication(row: MedicationEntity)

    @Query("DELETE FROM medications WHERE id = :id")
    abstract suspend fun deleteMedication(id: Long)

    @Query("UPDATE medications SET last_reminder_at = :at WHERE id = :id")
    abstract suspend fun setLastReminder(id: Long, at: Long)

    @Query("SELECT * FROM medication_doses WHERE date BETWEEN :fromDay AND :toDay")
    abstract fun observeDoses(fromDay: Long, toDay: Long): Flow<List<MedicationDoseEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertDose(row: MedicationDoseEntity): Long

    @Query("DELETE FROM medication_doses WHERE medication_id = :medicationId AND date = :day AND minute = :minute")
    abstract suspend fun deleteDose(medicationId: Long, day: Long, minute: Int)
}
