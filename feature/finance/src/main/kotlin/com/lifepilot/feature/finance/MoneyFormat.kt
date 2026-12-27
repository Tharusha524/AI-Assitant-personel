package com.lifepilot.feature.finance

import android.content.Context
import android.telephony.TelephonyManager
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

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

private val COMMON_CURRENCIES = listOf("LKR", "USD", "EUR", "GBP", "INR", "AUD", "CAD", "AED", "SGD", "JPY", "QAR", "SAR", "KWD", "MYR")

internal fun currencyName(code: String, locale: Locale): String =
    runCatching { Currency.getInstance(code).getDisplayName(locale) }.getOrDefault(code)

internal fun monthTitle(month: YearMonth, locale: Locale): String =
    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
