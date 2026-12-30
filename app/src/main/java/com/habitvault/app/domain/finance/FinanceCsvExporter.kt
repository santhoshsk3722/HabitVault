package com.habitvault.app.domain.finance

import java.util.Locale

/**
 * Pure RFC-4180 CSV exporter for Money Vault transactions.
 * Excludes demo records and formats INR minor units into decimal values.
 */
object FinanceCsvExporter {

    private const val HEADER = "Date,Type,Amount,Currency,Category,Merchant,Payment Method,Note"

    fun exportTransactionsCsv(
        transactions: List<FinanceTransaction>,
        categoriesById: Map<Long, FinanceCategory>
    ): String {
        val sb = StringBuilder()
        sb.appendLine(HEADER)
        transactions
            .asSequence()
            .filter { !it.isDemo }
            .sortedByDescending { it.occurredDate }
            .forEach { tx ->
                val categoryName = tx.categoryId?.let { categoriesById[it]?.name }.orEmpty()
                val amountDecimal = formatMinorUnits(tx.amountMinor)
                val row = listOf(
                    tx.occurredDate.toString(),
                    tx.type.label,
                    amountDecimal,
                    tx.currencyCode,
                    categoryName,
                    tx.merchant,
                    tx.paymentMethod,
                    tx.note
                ).joinToString(",") { escapeCsv(it) }
                sb.appendLine(row)
            }
        return sb.toString()
    }

    private fun formatMinorUnits(minor: Long): String {
        val whole = minor / 100L
        val frac = kotlin.math.abs(minor % 100L)
        return String.format(Locale.US, "%d.%02d", whole, frac)
    }

    private fun escapeCsv(value: String): String {
        val needsQuoting = value.contains(',') || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        if (!needsQuoting) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
