package com.lifepilot.domain.finance

import java.time.LocalDate
import java.time.YearMonth

/** Spending in one category for a month, with its budget if it has one. */
data class CategoryTotal(
    /** Null for entries without a category. */
    val category: MoneyCategory?,
    val amount: Long,
) {
    val budget: Long? get() = category?.monthlyBudget

    /** Share of the budget used; null without a budget. Can pass 1. */
    val budgetUsed: Float? get() = budget?.takeIf { it > 0 }?.let { amount.toFloat() / it }
}

/** Something about this month's spending worth a look. Worked out from the user's own history. */
sealed interface SpendingInsight {
    /** A category passed its budget. */
    data class OverBudget(val category: MoneyCategory, val spent: Long, val budget: Long) : SpendingInsight

    /** At least 90 % of a budget used with a week or more of the month left. */
    data class NearBudget(val category: MoneyCategory, val spent: Long, val budget: Long) : SpendingInsight

    /** Spending in a category so far this month is well above what it usually is by this day. */
    data class AboveUsual(val category: MoneyCategory?, val spent: Long, val usual: Long) : SpendingInsight

    /** One expense much larger than this category's usual ones. */
    data class LargeExpense(val entry: MoneyEntry, val category: MoneyCategory?, val typical: Long) : SpendingInsight
}

/**
 * One month of money: totals, spending by category (largest first), spending per day, and
 * insights. Pure: the same entries always give the same report.
 */
data class MonthReport(
    val month: YearMonth,
    val income: Long,
    val expense: Long,
    val byCategory: List<CategoryTotal>,
    /** Expense per day of the month, index 0 = day 1. */
    val dailyExpense: List<Long>,
    val insights: List<SpendingInsight>,
) {
    val balance: Long get() = income - expense

    companion object {
        /** Months of history compared against; fewer is fine, none means no "above usual". */
        const val HISTORY_MONTHS = 3

        /** "Above usual" needs this much more than usual... */
        const val ABOVE_USUAL_FACTOR = 1.5

        /** ...and the difference must be at least this share of a usual month's total spending. */
        const val ABOVE_USUAL_MIN_SHARE = 0.05

        /** A "large expense" is this many times the category's median... */
        const val LARGE_FACTOR = 3.0

        /** ...measured over at least this many earlier expenses in the last 90 days. */
        const val LARGE_MIN_HISTORY = 5

        fun from(
            month: YearMonth,
            entries: List<MoneyEntry>,
            categories: List<MoneyCategory>,
            today: LocalDate,
        ): MonthReport {
            val byId = categories.associateBy { it.id }
            val inMonth = entries.filter { YearMonth.from(it.date) == month }
            val expenses = inMonth.filter { it.type == EntryType.EXPENSE }
            val income = inMonth.filter { it.type == EntryType.INCOME }.sumOf { it.amount }
            val expense = expenses.sumOf { it.amount }

            val byCategory = expenses.groupBy { it.categoryId?.let(byId::get) }
                .map { (category, list) -> CategoryTotal(category, list.sumOf { it.amount }) }
                .sortedByDescending { it.amount }

            val daily = MutableList(month.lengthOfMonth()) { 0L }
            expenses.forEach { daily[it.date.dayOfMonth - 1] += it.amount }

            val insights = buildList {
                addAll(budgetInsights(byCategory, month, today))
                if (month == YearMonth.from(today)) {
                    addAll(aboveUsual(entries, byId, month, today, byCategory))
                    addAll(largeExpenses(entries, byId, month))
                }
            }
            return MonthReport(month, income, expense, byCategory, daily, insights)
        }

        private fun budgetInsights(totals: List<CategoryTotal>, month: YearMonth, today: LocalDate): List<SpendingInsight> {
            val current = month == YearMonth.from(today)
            val daysLeft = if (current) month.lengthOfMonth() - today.dayOfMonth else 0
            return totals.mapNotNull { total ->
                val category = total.category ?: return@mapNotNull null
                val budget = category.monthlyBudget?.takeIf { it > 0 } ?: return@mapNotNull null
                when {
                    total.amount > budget -> SpendingInsight.OverBudget(category, total.amount, budget)
                    current && daysLeft >= 7 && total.amount * 10 >= budget * 9 ->
                        SpendingInsight.NearBudget(category, total.amount, budget)
                    else -> null
                }
            }
        }

        /**
         * Compares spending up to today's day of the month with the same days of earlier months,
         * so the 10th is compared with earlier 10ths, not with whole months.
         */
        private fun aboveUsual(
            entries: List<MoneyEntry>,
            byId: Map<Long, MoneyCategory>,
            month: YearMonth,
            today: LocalDate,
            current: List<CategoryTotal>,
        ): List<SpendingInsight> {
            val expenses = entries.filter { it.type == EntryType.EXPENSE }
            val history = (1..HISTORY_MONTHS).map { month.minusMonths(it.toLong()) }
                .filter { m -> expenses.any { YearMonth.from(it.date) == m } }
            if (history.isEmpty()) return emptyList()
            val usualMonthTotal = history.sumOf { m -> expenses.filter { YearMonth.from(it.date) == m }.sumOf { it.amount } } / history.size
            val minDifference = (usualMonthTotal * ABOVE_USUAL_MIN_SHARE).toLong()
            return current.mapNotNull { total ->
                val categoryId = total.category?.id
                val usual = history.sumOf { m ->
                    val lastDay = minOf(today.dayOfMonth, m.lengthOfMonth())
                    expenses.filter { YearMonth.from(it.date) == m && it.date.dayOfMonth <= lastDay && it.categoryId == categoryId }
                        .sumOf { it.amount }
                } / history.size
                val spent = total.amount
                if (spent >= usual * ABOVE_USUAL_FACTOR && spent - usual >= minDifference && spent - usual > 0 && usual > 0) {
                    SpendingInsight.AboveUsual(total.category ?: categoryId?.let(byId::get), spent, usual)
                } else {
                    null
                }
            }
        }

        private fun largeExpenses(
            entries: List<MoneyEntry>,
            byId: Map<Long, MoneyCategory>,
            month: YearMonth,
        ): List<SpendingInsight> {
            val expenses = entries.filter { it.type == EntryType.EXPENSE }
            return expenses.filter { YearMonth.from(it.date) == month }.mapNotNull { entry ->
                val earlier = expenses.filter {
                    it.id != entry.id && it.categoryId == entry.categoryId &&
                        it.date < entry.date && !it.date.isBefore(entry.date.minusDays(90))
                }
                if (earlier.size < LARGE_MIN_HISTORY) return@mapNotNull null
                val median = earlier.map { it.amount }.sorted().let { it[it.size / 2] }
                if (entry.amount >= median * LARGE_FACTOR) {
                    SpendingInsight.LargeExpense(entry, entry.categoryId?.let(byId::get), median)
                } else {
                    null
                }
            }.sortedByDescending { it.entry.amount }.take(3)
        }
    }
}
