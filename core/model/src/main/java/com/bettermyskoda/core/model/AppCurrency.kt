package com.bettermyskoda.core.model

import java.util.Locale

/**
 * Supported currencies for home display and travel charging/refuel entries.
 * All codes are supported by the free ECB Frankfurter exchange-rate API.
 */
enum class AppCurrency(
    val code: String,
    val symbol: String,
    val displayName: String,
) {
    EUR("EUR", "€", "Euro"),
    CZK("CZK", "Kč", "Czech Koruna"),
    GBP("GBP", "£", "British Pound"),
    USD("USD", "$", "US Dollar"),
    PLN("PLN", "zł", "Polish Złoty"),
    CHF("CHF", "CHF", "Swiss Franc"),
    AUD("AUD", "A$", "Australian Dollar"),
    NZD("NZD", "NZ$", "New Zealand Dollar"),
    ZAR("ZAR", "R", "South African Rand"),
    SEK("SEK", "kr", "Swedish Krona"),
    NOK("NOK", "kr", "Norwegian Krone"),
    DKK("DKK", "kr", "Danish Krone"),
    HUF("HUF", "Ft", "Hungarian Forint");

    fun format(amount: Double, decimals: Int = 0): String {
        val num = String.format(Locale.ROOT, "%.${decimals}f", amount)
        return when (this) {
            EUR, GBP, USD, AUD, NZD, ZAR -> "$symbol$num"
            else -> "$num $symbol"
        }
    }

    companion object {
        fun fromCode(code: String?): AppCurrency =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EUR
    }
}
