package com.habitvault.app.domain.finance

import java.math.BigDecimal
import java.math.RoundingMode

object MoneyFormatter {
    const val DEFAULT_CURRENCY = "INR"

    fun symbolFor(currencyCode: String): String = when (currencyCode.uppercase()) {
        "INR" -> "₹"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        else -> "$currencyCode "
    }

    /**
     * Parses a user-entered monetary string (e.g. "1,250.50", "₹500", "99.5") into exact minor units (paise/cents).
     * Returns null when blank, non-numeric, <= 0, has more than 2 fractional digits, or overflows Long.
     */
    fun parseToMinorUnits(rawInput: String): Long? {
        val cleaned = rawInput
            .trim()
            .replace(",", "")
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd.signum() <= 0) return null
            if (bd.scale() > 2) return null
            bd.movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun format(
        amountMinor: Long,
        currencyCode: String = DEFAULT_CURRENCY,
        showDecimalsWhenWhole: Boolean = false
    ): String {
        val negative = amountMinor < 0L
        val absMinor = if (amountMinor == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amountMinor)
        val whole = absMinor / 100L
        val fraction = absMinor % 100L
        val groupedWhole = if (currencyCode.equals("INR", ignoreCase = true)) {
            formatIndianGrouping(whole)
        } else {
            formatStandardGrouping(whole)
        }
        val signPrefix = if (negative) "-" else ""
        val symbol = symbolFor(currencyCode)
        return if (fraction != 0L || showDecimalsWhenWhole) {
            val fracStr = fraction.toString().padStart(2, '0')
            "$signPrefix$symbol$groupedWhole.$fracStr"
        } else {
            "$signPrefix$symbol$groupedWhole"
        }
    }

    fun formatCompact(amountMinor: Long, currencyCode: String = DEFAULT_CURRENCY): String {
        val negative = amountMinor < 0L
        val absRupees = kotlin.math.abs(amountMinor) / 100.0
        val signPrefix = if (negative) "-" else ""
        val symbol = symbolFor(currencyCode)
        return when {
            currencyCode.equals("INR", ignoreCase = true) && absRupees >= 10_000_000.0 ->
                String.format(java.util.Locale.US, "%s%s%.1fCr", signPrefix, symbol, absRupees / 10_000_000.0)
            currencyCode.equals("INR", ignoreCase = true) && absRupees >= 100_000.0 ->
                String.format(java.util.Locale.US, "%s%s%.1fL", signPrefix, symbol, absRupees / 100_000.0)
            absRupees >= 1_000.0 ->
                String.format(java.util.Locale.US, "%s%s%.1fk", signPrefix, symbol, absRupees / 1_000.0)
            else -> format(amountMinor, currencyCode)
        }
    }

    fun toPlainInputString(amountMinor: Long): String {
        val whole = amountMinor / 100L
        val fraction = kotlin.math.abs(amountMinor % 100L)
        return if (fraction == 0L) {
            whole.toString()
        } else {
            "$whole.${fraction.toString().padStart(2, '0')}"
        }
    }

    private fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.substring(digits.length - 3)
        val remaining = digits.substring(0, digits.length - 3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count % 2 == 0 && i != 0) sb.append(',')
        }
        return sb.reverse().append(',').append(lastThree).toString()
    }

    private fun formatStandardGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val sb = StringBuilder()
        var count = 0
        for (i in digits.length - 1 downTo 0) {
            sb.append(digits[i])
            count++
            if (count % 3 == 0 && i != 0) sb.append(',')
        }
        return sb.reverse().toString()
    }
}
