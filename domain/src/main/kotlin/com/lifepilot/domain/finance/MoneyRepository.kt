package com.lifepilot.domain.finance

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface MoneyRepository {
    fun observeCategories(): Flow<List<MoneyCategory>>

    /** Entries dated [from]..[to] (both included), newest first. */
    fun observeEntries(from: LocalDate, to: LocalDate): Flow<List<MoneyEntry>>
    fun observeEntry(id: Long): Flow<MoneyEntry?>

    /** Refuses an invalid draft with [InvalidMoneyEntryException]. */
    suspend fun addEntry(draft: MoneyEntryDraft): Long
    suspend fun updateEntry(id: Long, draft: MoneyEntryDraft)
    suspend fun deleteEntry(id: Long)

    suspend fun addCategory(name: String, type: EntryType, monthlyBudget: Long?): Long
    suspend fun updateCategory(id: Long, name: String, monthlyBudget: Long?)

    /** Its entries are kept, without a category. */
    suspend fun deleteCategory(id: Long)

    /** Adds the starting categories once, when there are none yet. Names come from the UI's language. */
    suspend fun addDefaultCategoriesIfNone(expense: List<String>, income: List<String>)

    fun observeSavingsGoals(): Flow<List<SavingsGoal>>
    suspend fun addSavingsGoal(name: String, target: Long, deadline: LocalDate?): Long
    suspend fun updateSavingsGoal(id: Long, name: String, target: Long, deadline: LocalDate?)
    suspend fun deleteSavingsGoal(id: Long)

    /** Money put into a goal; a negative amount takes money out. */
    suspend fun addDeposit(goalId: Long, amount: Long, date: LocalDate)
}
