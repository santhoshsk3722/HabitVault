package com.habitvault.app.domain.detection

import com.habitvault.app.domain.finance.TransactionType

object TransactionClassifier {

    private val REFUND_REGEX = Regex(
        "\\b(refund(?:ed)?|reversal|reversed|chargeback|cancelled\\s+order\\s+credit|order\\s+refund)\\b",
        RegexOption.IGNORE_CASE
    )
    private val TRANSFER_REGEX = Regex(
        "\\b(self[-\\s]?transfer|own\\s+account|to\\s+own\\s+a/?c|internal\\s+transfer|a/?c\\s+to\\s+a/?c|transferred\\s+to\\s+(?:account|a/?c|own)|moved\\s+to\\s+savings|transferred\\s+to\\s+savings|between\\s+(?:your|own)\\s+accounts?|credit\\s+card\\s+bill\\s+pay(?:ment)?)\\b",
        RegexOption.IGNORE_CASE
    )
    private val INCOME_REGEX = Regex(
        "\\b(credited|received|deposited|salary\\s+credited|payout\\s+credited|interest\\s+credited|cashback\\s+credited|sent\\s+you)\\b",
        RegexOption.IGNORE_CASE
    )
    private val EXPENSE_REGEX = Regex(
        "\\b(debited|spent|paid|sent\\s+(?:rs\\.?|inr|₹|\\d)|withdrawn|purchase(?:d)?|charged|auto[-\\s]?debit(?:ed)?|payment\\s+of|you\\s+paid|paid\\s+to|money\\s+sent)\\b",
        RegexOption.IGNORE_CASE
    )

    fun classifyType(text: String): TransactionType? {
        return when {
            REFUND_REGEX.containsMatchIn(text) -> TransactionType.REFUND
            TRANSFER_REGEX.containsMatchIn(text) -> TransactionType.TRANSFER
            INCOME_REGEX.containsMatchIn(text) && !EXPENSE_REGEX.containsMatchIn(text) -> TransactionType.INCOME
            EXPENSE_REGEX.containsMatchIn(text) -> TransactionType.EXPENSE
            INCOME_REGEX.containsMatchIn(text) -> TransactionType.INCOME
            else -> null
        }
    }

    fun inferPaymentMethod(text: String, sourceApp: String): String {
        val lower = text.lowercase()
        return when {
            lower.contains("upi") || sourceApp.equals("PhonePe", true) ||
                sourceApp.equals("Google Pay", true) || sourceApp.equals("Paytm", true) ||
                sourceApp.equals("BHIM", true) -> "UPI"
            lower.contains("credit card") || lower.contains("debit card") || lower.contains("card xx") -> "Card"
            lower.contains("neft") || lower.contains("rtgs") || lower.contains("imps") -> "Bank Transfer"
            lower.contains("atm") || lower.contains("cash") -> "Cash"
            lower.contains("netbanking") || lower.contains("net banking") -> "Net Banking"
            else -> "UPI"
        }
    }

    fun suggestCategoryName(type: TransactionType, merchant: String, text: String): String? {
        if (type == TransactionType.TRANSFER) return null
        val haystack = "$merchant $text".lowercase()
        if (type == TransactionType.INCOME) {
            return when {
                haystack.contains("salary") || haystack.contains("payroll") -> "Salary"
                haystack.contains("freelance") || haystack.contains("consulting") || haystack.contains("invoice") -> "Freelance"
                haystack.contains("bonus") || haystack.contains("gift") || haystack.contains("dividend") -> "Bonus & Gift"
                else -> "Other Income"
            }
        }
        return when {
            anyOf(haystack, "swiggy", "zomato", "restaurant", "cafe", "coffee", "bakery", "dining", "pizza", "burger", "domino", "kfc", "mcdonald", "tea", "chai") -> "Food & Dining"
            anyOf(haystack, "blinkit", "zepto", "instamart", "bigbasket", "dmart", "grocery", "groceries", "supermarket", "freshmart", "reliance fresh", "dairy") -> "Groceries"
            anyOf(haystack, "uber", "ola", "rapido", "metro", "irctc", "fuel", "petrol", "diesel", "shell", "hpcl", "bpcl", "indane", "parking", "fastag", "toll") -> "Transport"
            anyOf(haystack, "rent", "electricity", "bescom", "water bill", "broadband", "airtel", "jio", "vi ", "gas bill", "landlord", "maintenance") -> "Bills & Rent"
            anyOf(haystack, "netflix", "spotify", "prime video", "hotstar", "youtube", "icloud", "google one", "subscription", "membership") -> "Subscriptions"
            anyOf(haystack, "pharmacy", "apollo", "medplus", "1mg", "hospital", "clinic", "doctor", "diagnostic", "lab", "health") -> "Health"
            anyOf(haystack, "amazon", "flipkart", "myntra", "ajio", "meesho", "store", "mall", "mart", "shop", "shoes", "clothing") -> "Shopping"
            else -> "Other Expense"
        }
    }

    private fun anyOf(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
