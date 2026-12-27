package com.lifepilot.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class MoneyTest {

    @Test
    fun amountsAreReadInMinorUnits() {
        assertEquals(125_000L, Money.parse("1250", "LKR"))
        assertEquals(125_050L, Money.parse("1,250.50", "LKR"))
        assertEquals(125_050L, Money.parse("1 250,50", "EUR"))
        assertEquals(125_000L, Money.parse("1,250", "USD"))
        assertEquals(50L, Money.parse(".5", "USD"))
        assertEquals(1_250L, Money.parse("1250", "JPY"))
        assertEquals(13L, Money.parse("12.5", "JPY"))
        assertEquals(1_250L, Money.parse("1.250", "KWD"))
    }

    @Test
    fun nonsenseAndZeroAreRefused() {
        assertNull(Money.parse("", "LKR"))
        assertNull(Money.parse("abc", "LKR"))
        assertNull(Money.parse("-5", "LKR"))
        assertNull(Money.parse("0", "LKR"))
        assertNull(Money.parse("0.001", "LKR"))
        assertNull(Money.parse("99999999999999999999", "LKR"))
        assertTrue(Money.isTooLarge("99999999999999999999", "LKR"))
        assertFalse(Money.isTooLarge("abc", "LKR"))
        assertFalse(Money.isTooLarge("10000000000", "LKR")) // exactly the limit is fine
        assertTrue(Money.isTooLarge("10000000000.01", "LKR"))
    }

    @Test
    fun editTextRoundTrips() {
        assertEquals("1250.50", Money.toInput(125_050, "LKR"))
        assertEquals("1500", Money.toInput(150_000, "LKR"))
        assertEquals("1500", Money.toInput(1_500, "JPY"))
        assertEquals(125_050L, Money.parse(Money.toInput(125_050, "LKR"), "LKR"))
    }

    @Test
    fun draftValidation() {
        val day = LocalDate.of(2026, 12, 26)
        assertEquals(listOf(MoneyEntryError.NO_AMOUNT), MoneyEntryDraft(amount = 0, date = day).validate())
        assertTrue(MoneyEntryDraft(amount = 100, date = day, note = "  lunch ").normalized().validate().isEmpty())
        assertEquals("lunch", MoneyEntryDraft(amount = 100, date = day, note = "  lunch ").normalized().note)
    }
}

class MonthReportTest {

    private val food = MoneyCategory(1, "Food", EntryType.EXPENSE, monthlyBudget = 20_000_00, position = 0)
    private val bus = MoneyCategory(2, "Transport", EntryType.EXPENSE, monthlyBudget = null, position = 1)
    private val salary = MoneyCategory(3, "Salary", EntryType.INCOME, monthlyBudget = null, position = 0)
    private val categories = listOf(food, bus, salary)
    private var nextId = 1L

    private fun expense(amount: Long, date: LocalDate, category: MoneyCategory? = food) =
        MoneyEntry(nextId++, EntryType.EXPENSE, amount, category?.id, "", date, Instant.EPOCH)

    private fun income(amount: Long, date: LocalDate) =
        MoneyEntry(nextId++, EntryType.INCOME, amount, salary.id, "", date, Instant.EPOCH)

    private val dec = YearMonth.of(2026, 12)
    private fun d(day: Int) = dec.atDay(day)

    @Test
    fun totalsAndCategoriesLargestFirst() {
        val entries = listOf(income(100_000_00, d(1)), expense(5_000_00, d(2)), expense(3_000_00, d(3), bus), expense(1_000_00, d(3)))
        val report = MonthReport.from(dec, entries, categories, today = d(26))

        assertEquals(100_000_00L, report.income)
        assertEquals(9_000_00L, report.expense)
        assertEquals(91_000_00L, report.balance)
        assertEquals(listOf("Food" to 6_000_00L, "Transport" to 3_000_00L), report.byCategory.map { it.category!!.name to it.amount })
        assertEquals(4_000_00L, report.dailyExpense[2])
        assertEquals(31, report.dailyExpense.size)
    }

    @Test
    fun otherMonthsAreLeftOut() {
        val entries = listOf(expense(5_000_00, d(2)), expense(7_000_00, LocalDate.of(2026, 11, 30)))
        assertEquals(5_000_00L, MonthReport.from(dec, entries, categories, today = d(26)).expense)
    }

    @Test
    fun budgetWarnings() {
        val over = MonthReport.from(dec, listOf(expense(21_000_00, d(5))), categories, today = d(10))
        assertTrue(over.insights.single() is SpendingInsight.OverBudget)

        val near = MonthReport.from(dec, listOf(expense(18_500_00, d(5))), categories, today = d(10))
        assertTrue(near.insights.single() is SpendingInsight.NearBudget)

        // Near the end of the month, 90 % is just the month going as planned.
        val late = MonthReport.from(dec, listOf(expense(18_500_00, d(5))), categories, today = d(28))
        assertTrue(late.insights.isEmpty())
    }

    @Test
    fun spendingWellAboveTheSameDaysOfEarlierMonths() {
        val history = (9..11).flatMap { m ->
            listOf(expense(2_000_00, LocalDate.of(2026, m, 3), bus), expense(2_000_00, LocalDate.of(2026, m, 20), bus))
        }
        // By the 10th, earlier months had 2,000 on transport; this month 5,000.
        val now = listOf(expense(2_500_00, d(2), bus), expense(2_500_00, d(8), bus))
        val report = MonthReport.from(dec, history + now, categories, today = d(10))

        val insight = report.insights.single() as SpendingInsight.AboveUsual
        assertEquals("Transport", insight.category!!.name)
        assertEquals(5_000_00L, insight.spent)
        assertEquals(2_000_00L, insight.usual)
    }

    @Test
    fun noHistoryMeansNoAboveUsual() {
        val report = MonthReport.from(dec, listOf(expense(9_000_00, d(2), bus)), categories, today = d(10))
        assertTrue(report.insights.isEmpty())
    }

    @Test
    fun oneExpenseMuchLargerThanUsual() {
        val usual = (1..6).map { expense(500_00, LocalDate.of(2026, 11, it * 4), bus) }
        val big = expense(4_000_00, d(12), bus)
        val report = MonthReport.from(dec, usual + big, categories, today = d(26))

        val insight = report.insights.filterIsInstance<SpendingInsight.LargeExpense>().single()
        assertEquals(big.id, insight.entry.id)
        assertEquals(500_00L, insight.typical)
    }

    @Test
    fun pastMonthsOnlyGetBudgetFacts() {
        val usual = (1..6).map { expense(500_00, LocalDate.of(2026, 10, it * 4), bus) }
        val report = MonthReport.from(YearMonth.of(2026, 11), usual + expense(4_000_00, LocalDate.of(2026, 11, 3), bus), categories, today = d(26))
        assertTrue(report.insights.isEmpty())
    }

    @Test
    fun savingsProgress() {
        val goal = SavingsGoal(1, "Laptop", target = 200_000_00, saved = 50_000_00, deadline = null, createdAt = Instant.EPOCH)
        assertEquals(0.25f, goal.progress)
        assertEquals(1f, goal.copy(saved = 300_000_00).progress)
        assertTrue(goal.copy(saved = 200_000_00).reached)
    }
}
