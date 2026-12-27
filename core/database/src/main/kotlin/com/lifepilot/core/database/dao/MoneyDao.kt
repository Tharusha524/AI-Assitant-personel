package com.lifepilot.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.lifepilot.core.database.entity.MoneyCategoryEntity
import com.lifepilot.core.database.entity.MoneyEntryEntity
import com.lifepilot.core.database.entity.SavingsDepositEntity
import com.lifepilot.core.database.entity.SavingsGoalEntity
import com.lifepilot.core.database.entity.SavingsGoalWithTotal
import kotlinx.coroutines.flow.Flow

@Dao
abstract class MoneyDao {
    @Query("SELECT * FROM money_categories ORDER BY type, position, id")
    abstract fun observeCategories(): Flow<List<MoneyCategoryEntity>>

    @Query("SELECT COUNT(*) FROM money_categories")
    abstract suspend fun categoryCount(): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM money_categories WHERE type = :type")
    abstract suspend fun maxPosition(type: String): Int

    @Query("SELECT * FROM money_categories WHERE id = :id")
    abstract suspend fun getCategory(id: Long): MoneyCategoryEntity?

    @Insert
    abstract suspend fun insertCategory(category: MoneyCategoryEntity): Long

    @Insert
    abstract suspend fun insertCategories(categories: List<MoneyCategoryEntity>)

    @Update
    abstract suspend fun updateCategory(category: MoneyCategoryEntity)

    @Query("DELETE FROM money_categories WHERE id = :id")
    abstract suspend fun deleteCategory(id: Long)

    @Transaction
    open suspend fun insertDefaultsIfEmpty(categories: List<MoneyCategoryEntity>) {
        if (categoryCount() == 0) insertCategories(categories)
    }

    @Query("SELECT * FROM money_entries WHERE date BETWEEN :fromDay AND :toDay ORDER BY date DESC, created_at DESC")
    abstract fun observeEntries(fromDay: Long, toDay: Long): Flow<List<MoneyEntryEntity>>

    @Query("SELECT * FROM money_entries WHERE id = :id")
    abstract fun observeEntry(id: Long): Flow<MoneyEntryEntity?>

    @Query("SELECT * FROM money_entries WHERE id = :id")
    abstract suspend fun getEntry(id: Long): MoneyEntryEntity?

    @Insert
    abstract suspend fun insertEntry(entry: MoneyEntryEntity): Long

    @Update
    abstract suspend fun updateEntry(entry: MoneyEntryEntity)

    @Query("DELETE FROM money_entries WHERE id = :id")
    abstract suspend fun deleteEntry(id: Long)

    @Query(
        "SELECT g.id, g.name, g.target, g.deadline, g.created_at, COALESCE(SUM(d.amount), 0) AS saved " +
            "FROM savings_goals g LEFT JOIN savings_deposits d ON d.goal_id = g.id GROUP BY g.id ORDER BY g.created_at",
    )
    abstract fun observeSavingsGoals(): Flow<List<SavingsGoalWithTotal>>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    abstract suspend fun getSavingsGoal(id: Long): SavingsGoalEntity?

    @Insert
    abstract suspend fun insertSavingsGoal(goal: SavingsGoalEntity): Long

    @Update
    abstract suspend fun updateSavingsGoal(goal: SavingsGoalEntity)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    abstract suspend fun deleteSavingsGoal(id: Long)

    @Insert
    abstract suspend fun insertDeposit(deposit: SavingsDepositEntity): Long
}
