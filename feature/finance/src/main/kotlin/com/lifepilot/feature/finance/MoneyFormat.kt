package com.lifepilot.feature.finance

import android.content.Context
import android.telephony.TelephonyManager
import com.lifepilot.domain.finance.Money
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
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

/**
 * The likely currency first, then the usual ones. The SIM or network country is the best guess:
 * the phone's language is often English (UK) or (US) far from those countries.
 */
internal fun currencyChoices(locale: Locale, countryIso: String? = null): List<String> {
    val fromCountry = countryIso?.takeIf { it.length == 2 }
        ?.let { runCatching { Currency.getInstance(Locale("", it.uppercase(Locale.ROOT))).currencyCode }.getOrNull() }
    val fromLocale = runCatching { Currency.getInstance(locale).currencyCode }.getOrNull()
    return (listOfNotNull(fromCountry, fromLocale) + COMMON_CURRENCIES).distinct()
}

/** The country of the SIM card, else of the mobile network; null on a phone without either. */
internal fun phoneCountry(context: Context): String? {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null
    return runCatching { telephony.simCountryIso?.takeIf { it.isNotBlank() } ?: telephony.networkCountryIso?.takeIf { it.isNotBlank() } }
        .getOrNull()
}

private val CODE_THEN_DIGIT = Regex("([A-Za-z]{2,})(\\d)")

private val COMMON_CURRENCIES = listOf("LKR", "USD", "EUR", "GBP", "INR", "AUD", "CAD", "AED", "SGD", "JPY", "QAR", "SAR", "KWD", "MYR")

internal fun currencyName(code: String, locale: Locale): String =
    runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrDefault(code)

internal fun monthTitle(month: YearMonth, locale: Locale): String =
    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
