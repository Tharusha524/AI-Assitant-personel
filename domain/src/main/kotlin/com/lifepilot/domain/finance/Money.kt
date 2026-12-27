package com.lifepilot.domain.finance

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

/**
 * Amounts are whole minor units (cents, cents of a rupee) in a Long, never floating point, so
 * adding up a year of entries is exact. The currency is one app-wide setting.
 */
object Money {
    /** Larger amounts are refused: a typing slip, not a real entry. */
    const val MAX_AMOUNT: Long = 1_000_000_000_000 // 10 billion with 2 decimals

    fun decimals(currencyCode: String): Int =
        runCatching { Currency.getInstance(currencyCode).defaultFractionDigits }.getOrDefault(2).coerceAtLeast(0)

    fun isValidCurrency(code: String): Boolean = runCatching { Currency.getInstance(code) }.isSuccess

    /**
     * Reads what the user typed: "1250", "1,250.50", "1 250,50" (the last separator followed by
     * at most [decimals] digits is the decimal point). Null for anything that is not an amount.
     */
    fun parse(text: String, currencyCode: String): Long? {
        val value = read(text, currencyCode) ?: return null
        if (value.signum() <= 0 || value > BigDecimal.valueOf(MAX_AMOUNT)) return null
        return value.toLong()
    }

    /** True when [text] is a real amount, just above [MAX_AMOUNT]: worth its own message. */
    fun isTooLarge(text: String, currencyCode: String): Boolean =
        read(text, currencyCode)?.let { it > BigDecimal.valueOf(MAX_AMOUNT) } ?: false

    private fun read(text: String, currencyCode: String): BigDecimal? {
        val decimals = decimals(currencyCode)
        val cleaned = text.trim().replace(" ", "").replace("\u00A0", "")
        if (cleaned.isEmpty() || !cleaned.all { it.isDigit() || it == ',' || it == '.' }) return null
        val lastSep = cleaned.indexOfLast { it == ',' || it == '.' }
        // Up to two digits after the last separator are decimals even for a currency without
        // them (rounded below); three or more mean it was a thousands separator.
        val afterSep = cleaned.length - lastSep - 1
        // "0.001" has no thousands: a thousands separator never follows a leading zero.
        val leadingZero = lastSep >= 0 && cleaned.substring(0, lastSep).filter { it.isDigit() }.let { it.isEmpty() || it.startsWith('0') }
        val (whole, fraction) = if (lastSep >= 0 && (afterSep in 1..maxOf(decimals, 2) || (afterSep > 0 && leadingZero))) {
            cleaned.substring(0, lastSep) to cleaned.substring(lastSep + 1)
        } else if (lastSep == cleaned.length - 1) {
            cleaned.dropLast(1) to ""
        } else {
            cleaned to ""
        }
        val digits = whole.filter { it.isDigit() }
        if (digits.isEmpty() && fraction.isEmpty()) return null
        return BigDecimal((digits.ifEmpty { "0" }) + "." + fraction.ifEmpty { "0" })
            .movePointRight(decimals)
            .setScale(0, RoundingMode.HALF_UP)
    }

    /** The plain number for an edit field: "1250.50", or "1500" for a whole amount. */
    fun toInput(amount: Long, currencyCode: String): String {
        val value = BigDecimal.valueOf(amount, decimals(currencyCode))
        return if (value.signum() == 0 || value.stripTrailingZeros().scale() <= 0) value.setScale(0).toPlainString() else value.toPlainString()
    }
}

enum class EntryType { INCOME, EXPENSE }

/** A money category such as Food or Salary. Expense categories may have a monthly budget. */
data class MoneyCategory(
    val id: Long,
    val name: String,
    val type: EntryType,
    /** Monthly limit in minor units; null means no budget. */
    val monthlyBudget: Long?,
    val position: Int,
)

/** One income or expense. */
data class MoneyEntry(
    val id: Long,
    val type: EntryType,
    val amount: Long,
    val categoryId: Long?,
    val note: String,
    val date: LocalDate,
    val createdAt: Instant,
) {
    fun toDraft() = MoneyEntryDraft(type, amount, categoryId, note, date)
}

data class MoneyEntryDraft(
    val type: EntryType = EntryType.EXPENSE,
    val amount: Long = 0,
    val categoryId: Long? = null,
    val note: String = "",
    val date: LocalDate,
) {
    fun normalized(): MoneyEntryDraft = copy(note = note.trim())

    fun validate(): List<MoneyEntryError> = buildList {
        if (amount <= 0) add(MoneyEntryError.NO_AMOUNT)
        if (amount > Money.MAX_AMOUNT) add(MoneyEntryError.TOO_LARGE)
        if (note.length > MAX_NOTE) add(MoneyEntryError.NOTE_TOO_LONG)
    }

    companion object {
        const val MAX_NOTE = 200
    }
}

enum class MoneyEntryError { NO_AMOUNT, TOO_LARGE, NOTE_TOO_LONG }

class InvalidMoneyEntryException(val errors: List<MoneyEntryError>) : IllegalArgumentException("Invalid entry: $errors")

/** Money put aside for something. [saved] is the sum of its deposits (withdrawals are negative). */
data class SavingsGoal(
    val id: Long,
    val name: String,
    val target: Long,
    val saved: Long,
    val deadline: LocalDate?,
    val createdAt: Instant,
) {
    /** 0..1; a goal saved past its target shows as full. */
    val progress: Float get() = if (target <= 0) 0f else (saved.toFloat() / target).coerceIn(0f, 1f)
    val reached: Boolean get() = saved >= target
}

object MoneyLimits {
    const val MAX_NAME = 60
}
