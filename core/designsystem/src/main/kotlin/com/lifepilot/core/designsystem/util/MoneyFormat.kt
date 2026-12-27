package com.lifepilot.core.designsystem.util

import com.lifepilot.domain.finance.Money
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Shows amounts in the user's currency, without ".00" on whole amounts. */
class MoneyFormat(val currencyCode: String, private val locale: Locale) {
    private val decimals = Money.decimals(currencyCode)
    private val format = NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(currencyCode)
    }

    val symbol: String get() = Currency.getInstance(currencyCode).getSymbol(locale)

    fun format(amount: Long): String {
        val whole = decimals == 0 || amount % pow10(decimals) == 0L
        format.minimumFractionDigits = if (whole) 0 else decimals
        format.maximumFractionDigits = if (whole) 0 else decimals
        // Some languages print a code with no space ("LKR1,500"); add one so it reads clearly.
        return format.format(BigDecimal.valueOf(amount, decimals)).replace(CODE_THEN_DIGIT, "$1\u00A0$2")
    }

    /** "+LKR 500" or "−LKR 500"; a real minus sign so it reads clearly. */
    fun signed(amount: Long): String = (if (amount < 0) "\u2212" else "+") + format(kotlin.math.abs(amount))

    private fun pow10(n: Int): Long = (1..n).fold(1L) { acc, _ -> acc * 10 }
}

private val CODE_THEN_DIGIT = Regex("([A-Za-z]{2,})(\\d)")
