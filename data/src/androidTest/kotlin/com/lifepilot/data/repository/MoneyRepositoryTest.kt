package com.lifepilot.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.LifePilotDatabase
import com.lifepilot.domain.finance.EntryType
import com.lifepilot.domain.finance.InvalidMoneyEntryException
import com.lifepilot.domain.finance.MoneyEntryDraft
import com.lifepilot.domain.finance.MoneyEntryError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class MoneyRepositoryTest {

    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 26)
    private val clock = object : TimeSource {
        override fun now(): Instant = today.atTime(10, 0).atZone(zone).toInstant()
        override fun zone(): ZoneId = zone
    }

    private lateinit var db: LifePilotDatabase
    private lateinit var money: DefaultMoneyRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LifePilotDatabase::class.java).build()
        money = DefaultMoneyRepository(db.moneyDao(), clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun defaultCategoriesAreAddedOnlyOnce() = runTest {
        money.addDefaultCategoriesIfNone(listOf("Food", "Transport"), listOf("Salary"))
        money.addDefaultCategoriesIfNone(listOf("Food", "Transport"), listOf("Salary"))
        val cats = money.observeCategories().first()
        assertEquals(3, cats.size)
        assertEquals(listOf("Food", "Transport"), cats.filter { it.type == EntryType.EXPENSE }.map { it.name })
        val id = money.addCategory("  Rent  ", EntryType.EXPENSE, 5_000_000)
        val rent = money.observeCategories().first().single { it.id == id }
        assertEquals("Rent", rent.name)
        assertEquals(2, rent.position)
        assertEquals(5_000_000L, rent.monthlyBudget)
    }

    @Test
    fun entriesAreFilteredByDateAndKeptWhenTheirCategoryIsDeleted() = runTest {
        val food = money.addCategory("Food", EntryType.EXPENSE, null)
        val lunch = money.addEntry(MoneyEntryDraft(EntryType.EXPENSE, 150_000, food, " Lunch ", today))
        money.addEntry(MoneyEntryDraft(EntryType.INCOME, 9_000_000, null, "", today.minusMonths(1)))

        val month = money.observeEntries(today.withDayOfMonth(1), today).first()
        assertEquals(1, month.size)
        assertEquals("Lunch", month.single().note)

        money.updateEntry(lunch, month.single().toDraft().copy(amount = 175_000))
        assertEquals(175_000L, money.observeEntry(lunch).first()?.amount)

        money.deleteCategory(food)
        assertNull(money.observeEntry(lunch).first()?.categoryId)

        money.deleteEntry(lunch)
        assertNull(money.observeEntry(lunch).first())
    }

    @Test
    fun invalidEntriesAreRefused() = runTest {
        try {
            money.addEntry(MoneyEntryDraft(EntryType.EXPENSE, 0, null, "", today))
            fail("Expected refusal")
        } catch (e: InvalidMoneyEntryException) {
            assertTrue(MoneyEntryError.NO_AMOUNT in e.errors)
        }
    }

    @Test
    fun savingsGoalsAddUpDepositsAndWithdrawals() = runTest {
        val laptop = money.addSavingsGoal("Laptop", 25_000_000, today.plusMonths(6))
        money.addDeposit(laptop, 10_000_000, today)
        money.addDeposit(laptop, -2_000_000, today)
        val goal = money.observeSavingsGoals().first().single()
        assertEquals(8_000_000L, goal.saved)
        assertEquals(0.32f, goal.progress, 0.001f)

        money.deleteSavingsGoal(laptop)
        assertTrue(money.observeSavingsGoals().first().isEmpty())
        db.query("SELECT COUNT(*) FROM savings_deposits", null).use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }
}
