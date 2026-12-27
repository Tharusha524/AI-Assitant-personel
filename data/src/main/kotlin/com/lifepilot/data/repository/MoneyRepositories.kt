package com.lifepilot.data.repository

import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.dao.MoneyDao
import com.lifepilot.core.database.entity.MoneyCategoryEntity
import com.lifepilot.core.database.entity.MoneyEntryEntity
import com.lifepilot.core.database.entity.SavingsDepositEntity
import com.lifepilot.core.database.entity.SavingsGoalEntity
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.InvalidMoneyEntryException
import com.lifepilot.domain.finance.Money
import com.lifepilot.domain.finance.MoneyCategory
import com.lifepilot.domain.finance.MoneyEntry
import com.lifepilot.domain.finance.MoneyEntryDraft
import com.lifepilot.domain.finance.MoneyLimits
import com.lifepilot.domain.finance.MoneyRepository
import com.lifepilot.domain.finance.SavingsGoal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

internal class DefaultMoneyRepository @Inject constructor(
    private val dao: MoneyDao,
    private val time: TimeSource,
) : MoneyRepository {

    override fun observeCategories(): Flow<List<MoneyCategory>> =
        dao.observeCategories().map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeEntries(from: LocalDate, to: LocalDate): Flow<List<MoneyEntry>> =
        dao.observeEntries(from.toEpochDay(), to.toEpochDay()).map { rows -> rows.map { it.toDomain() } }.distinctUntilChanged()

    override fun observeEntry(id: Long): Flow<MoneyEntry?> = dao.observeEntry(id).map { it?.toDomain() }.distinctUntilChanged()

    override suspend fun addEntry(draft: MoneyEntryDraft): Long {
        val d = checked(draft)
        return dao.insertEntry(
            MoneyEntryEntity(type = d.type.name, amount = d.amount, categoryId = d.categoryId, note = d.note, date = d.date.toEpochDay(), createdAt = now()),
        )
    }

    override suspend fun updateEntry(id: Long, draft: MoneyEntryDraft) {
        val d = checked(draft)
        val old = dao.getEntry(id) ?: return
        dao.updateEntry(old.copy(type = d.type.name, amount = d.amount, categoryId = d.categoryId, note = d.note, date = d.date.toEpochDay()))
    }

    override suspend fun deleteEntry(id: Long) = dao.deleteEntry(id)

    override suspend fun addCategory(name: String, type: EntryType, monthlyBudget: Long?): Long =
        dao.insertCategory(
            MoneyCategoryEntity(name = cleanName(name), type = type.name, monthlyBudget = cleanBudget(monthlyBudget), position = dao.maxPosition(type.name) + 1),
        )

    override suspend fun updateCategory(id: Long, name: String, monthlyBudget: Long?) {
        val old = dao.getCategory(id) ?: return
        dao.updateCategory(old.copy(name = cleanName(name), monthlyBudget = cleanBudget(monthlyBudget)))
    }

    override suspend fun deleteCategory(id: Long) = dao.deleteCategory(id)

    override suspend fun addDefaultCategoriesIfNone(expense: List<String>, income: List<String>) {
        val rows = expense.mapIndexed { i, n -> MoneyCategoryEntity(name = cleanName(n), type = EntryType.EXPENSE.name, position = i) } +
            income.mapIndexed { i, n -> MoneyCategoryEntity(name = cleanName(n), type = EntryType.INCOME.name, position = i) }
        dao.insertDefaultsIfEmpty(rows)
    }

    override fun observeSavingsGoals(): Flow<List<SavingsGoal>> =
        dao.observeSavingsGoals().map { rows ->
            rows.map { SavingsGoal(it.id, it.name, it.target, it.saved, it.deadline?.let(LocalDate::ofEpochDay), Instant.ofEpochMilli(it.createdAt)) }
        }.distinctUntilChanged()

    override suspend fun addSavingsGoal(name: String, target: Long, deadline: LocalDate?): Long =
        dao.insertSavingsGoal(SavingsGoalEntity(name = cleanName(name), target = cleanTarget(target), deadline = deadline?.toEpochDay(), createdAt = now()))

    override suspend fun updateSavingsGoal(id: Long, name: String, target: Long, deadline: LocalDate?) {
        val old = dao.getSavingsGoal(id) ?: return
        dao.updateSavingsGoal(old.copy(name = cleanName(name), target = cleanTarget(target), deadline = deadline?.toEpochDay()))
    }

    override suspend fun deleteSavingsGoal(id: Long) = dao.deleteSavingsGoal(id)

    override suspend fun addDeposit(goalId: Long, amount: Long, date: LocalDate) {
        require(amount != 0L && kotlin.math.abs(amount) <= Money.MAX_AMOUNT) { "Bad deposit amount" }
        dao.insertDeposit(SavingsDepositEntity(goalId = goalId, amount = amount, date = date.toEpochDay(), createdAt = now()))
    }

    private fun now() = time.now().toEpochMilli()

    private fun checked(draft: MoneyEntryDraft): MoneyEntryDraft {
        val d = draft.normalized()
        val errors = d.validate()
        if (errors.isNotEmpty()) throw InvalidMoneyEntryException(errors)
        return d
    }

    private fun cleanName(name: String): String {
        val n = name.trim().take(MoneyLimits.MAX_NAME)
        require(n.isNotEmpty()) { "A name cannot be empty" }
        return n
    }

    private fun cleanBudget(budget: Long?): Long? = budget?.takeIf { it > 0 }?.coerceAtMost(Money.MAX_AMOUNT)

    private fun cleanTarget(target: Long): Long {
        require(target in 1..Money.MAX_AMOUNT) { "Bad target" }
        return target
    }
}

private fun MoneyCategoryEntity.toDomain() =
    MoneyCategory(id, name, EntryType.valueOf(type), monthlyBudget, position)

private fun MoneyEntryEntity.toDomain() =
    MoneyEntry(id, EntryType.valueOf(type), amount, categoryId, note, LocalDate.ofEpochDay(date), Instant.ofEpochMilli(createdAt))
