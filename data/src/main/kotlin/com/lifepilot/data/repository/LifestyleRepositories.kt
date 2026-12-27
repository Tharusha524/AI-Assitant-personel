package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.LifestyleDao
import com.lifepilot.core.database.entity.ExerciseSessionEntity
import com.lifepilot.core.database.entity.MedicationDoseEntity
import com.lifepilot.core.database.entity.MedicationEntity
import com.lifepilot.core.database.entity.SleepLogEntity
import com.lifepilot.core.database.entity.WaterIntakeEntity
import com.lifepilot.domain.lifestyle.ExerciseKind
import com.lifepilot.domain.lifestyle.ExerciseSession
import com.lifepilot.domain.lifestyle.InvalidMedicationException
import com.lifepilot.domain.lifestyle.LifestyleLimits
import com.lifepilot.domain.lifestyle.LifestyleRepository
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.lifestyle.MedicationDose
import com.lifepilot.domain.lifestyle.MedicationDraft
import com.lifepilot.domain.lifestyle.SleepLog
import com.lifepilot.domain.lifestyle.WaterDrink
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

internal class DefaultLifestyleRepository @Inject constructor(
    private val dao: LifestyleDao,
    private val time: TimeSource,
) : LifestyleRepository {

    override fun observeWater(from: LocalDate, to: LocalDate): Flow<List<WaterDrink>> =
        dao.observeWater(from.toEpochDay(), to.toEpochDay())
            .map { rows -> rows.map { WaterDrink(it.id, LocalDate.ofEpochDay(it.date), it.amountMl, Instant.ofEpochMilli(it.createdAt)) } }
            .distinctUntilChanged()

    override suspend fun addWater(amountMl: Int, date: LocalDate): Long {
        require(amountMl in 1..LifestyleLimits.MAX_DRINK_ML) { "Bad amount" }
        return dao.insertWater(WaterIntakeEntity(date = date.toEpochDay(), amountMl = amountMl, createdAt = now()))
    }

    override suspend fun deleteWater(id: Long) = dao.deleteWater(id)

    override fun observeExercise(from: LocalDate, to: LocalDate): Flow<List<ExerciseSession>> =
        dao.observeExercise(from.toEpochDay(), to.toEpochDay()).map { rows ->
            rows.map {
                ExerciseSession(
                    it.id,
                    LocalDate.ofEpochDay(it.date),
                    ExerciseKind.entries.firstOrNull { k -> k.name == it.kind } ?: ExerciseKind.OTHER,
                    it.minutes,
                    it.note,
                    Instant.ofEpochMilli(it.createdAt),
                )
            }
        }.distinctUntilChanged()

    override suspend fun addExercise(kind: ExerciseKind, minutes: Int, note: String, date: LocalDate): Long {
        require(minutes in 1..LifestyleLimits.MAX_EXERCISE_MINUTES) { "Bad minutes" }
        return dao.insertExercise(
            ExerciseSessionEntity(date = date.toEpochDay(), kind = kind.name, minutes = minutes, note = note.trim().take(LifestyleLimits.MAX_NOTE), createdAt = now()),
        )
    }

    override suspend fun deleteExercise(id: Long) = dao.deleteExercise(id)

    override fun observeSleep(from: LocalDate, to: LocalDate): Flow<List<SleepLog>> =
        dao.observeSleep(from.toEpochDay(), to.toEpochDay()).map { rows ->
            rows.map { SleepLog(it.id, LocalDate.ofEpochDay(it.date), minuteOfDayToLocalTime(it.bedtimeMinute), minuteOfDayToLocalTime(it.wakeMinute)) }
        }.distinctUntilChanged()

    override suspend fun saveSleep(date: LocalDate, bedtime: LocalTime, wakeTime: LocalTime) {
        require(bedtime != wakeTime) { "No sleep" }
        dao.replaceSleep(SleepLogEntity(date = date.toEpochDay(), bedtimeMinute = bedtime.toMinuteOfDay(), wakeMinute = wakeTime.toMinuteOfDay(), createdAt = now()))
    }

    override suspend fun deleteSleep(id: Long) = dao.deleteSleep(id)

    override fun observeMedications(): Flow<List<Medication>> =
        dao.observeMedications().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeMedication(id: Long): Flow<Medication?> = dao.observeMedication(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun addMedication(draft: MedicationDraft): Long {
        val d = checked(draft)
        return dao.insertMedication(MedicationEntity(name = d.name, dose = d.dose, times = d.times.encode(), active = d.active, createdAt = now()))
    }

    override suspend fun updateMedication(id: Long, draft: MedicationDraft) {
        val d = checked(draft)
        val old = dao.getMedication(id) ?: return
        dao.updateMedication(old.copy(name = d.name, dose = d.dose, times = d.times.encode(), active = d.active))
    }

    override suspend fun deleteMedication(id: Long) = dao.deleteMedication(id)

    override fun observeDoses(from: LocalDate, to: LocalDate): Flow<List<MedicationDose>> =
        dao.observeDoses(from.toEpochDay(), to.toEpochDay()).map { rows ->
            rows.map { MedicationDose(it.id, it.medicationId, LocalDate.ofEpochDay(it.date), minuteOfDayToLocalTime(it.minute), Instant.ofEpochMilli(it.takenAt)) }
        }.distinctUntilChanged()

    override suspend fun markTaken(medicationId: Long, date: LocalDate, time: LocalTime) {
        dao.insertDose(MedicationDoseEntity(medicationId = medicationId, date = date.toEpochDay(), minute = time.toMinuteOfDay(), takenAt = now()))
    }

    override suspend fun unmarkTaken(medicationId: Long, date: LocalDate, time: LocalTime) =
        dao.deleteDose(medicationId, date.toEpochDay(), time.toMinuteOfDay())

    override suspend fun markReminderShown(medicationId: Long, at: Instant) = dao.setLastReminder(medicationId, at.toEpochMilli())

    private fun now() = time.now().toEpochMilli()

    private fun checked(draft: MedicationDraft): MedicationDraft {
        val d = draft.normalized()
        val errors = d.validate()
        if (errors.isNotEmpty()) throw InvalidMedicationException(errors)
        return d
    }
}

private fun List<LocalTime>.encode(): String = joinToString(",") { it.toMinuteOfDay().toString() }

private fun MedicationEntity.toDomain() = Medication(
    id = id,
    name = name,
    dose = dose,
    times = times.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { m -> m in 0 until 24 * 60 } }.distinct().sorted().map(::minuteOfDayToLocalTime),
    active = active,
    createdAt = Instant.ofEpochMilli(createdAt),
    lastReminderAt = lastReminderAt?.let(Instant::ofEpochMilli),
)
