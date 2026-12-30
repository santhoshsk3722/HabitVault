package com.habitvault.app.domain.detection

import com.habitvault.app.domain.finance.MoneyFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure local parser for financial SMS and app notifications.
 *
 * Security & Privacy rules:
 * - Hard-blocks OTPs, PINs, CVVs, passwords, login codes, and redacted Android system placeholders.
 * - Filters promotional offers, payment requests, and failed/declined transactions.
 * - Never logs message bodies and never commits real personal banking messages.
 */
object TransactionMessageParser {

    // Sensitive auth/OTP/credential patterns — immediately rejected before any parsing.
    private val SENSITIVE_BLOCK_REGEX = Regex(
        "\\b(otp|one[-\\s]?time\\s+pass(?:word|code)|verification\\s+code|login\\s+code|security\\s+code|passcode|mpin|tpin|upi\\s+pin|atm\\s+pin|cvv|cvc|2fa|auth(?:entication)?\\s+code|do\\s+not\\s+share|never\\s+share|secret\\s+code|reset\\s+password)\\b",
        RegexOption.IGNORE_CASE
    )

    // Non-completed / promotional / reminder noise.
    private val NOISE_BLOCK_REGEX = Regex(
        "\\b(sensitive\\s+notification\\s+content\\s+hidden|pre[-\\s]?approved|apply\\s+now|eligible\\s+for|flat\\s+\\d+%\\s+off|up\\s*to\\s+\\d+%|win\\s+(?:rs\\.?|inr|₹)|claim\\s+(?:now|your)|bill\\s+(?:is\\s+)?generated|minimum\\s+due|total\\s+due|credit\\s+limit|available\\s+limit|emi\\s+due|due\\s+on|payment\\s+due|declined|failed|unsuccessful|insufficient\\s+balance|could\\s+not\\s+be\\s+processed|has\\s+requested|requested\\s+(?:money|rs\\.?|inr|₹)|collect\\s+request|approve\\s+payment|mandate\\s+created)\\b",
        RegexOption.IGNORE_CASE
    )

    private val AMOUNT_REGEX = Regex(
        "(?<symbol>₹|Rs\\.?|INR|USD|\\$|EUR|€|GBP|£)\\s*(?<value>[0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )

    private val REF_REGEX = Regex(
        "(?:UTR|UPI\\s*Ref(?:\\.?\\s*No\\.?)?|Ref(?:erence)?\\s*(?:No\\.?|ID|#)?|Txn\\s*ID|Transaction\\s*ID|RRN|IMPS\\s*Ref)\\s*[:\\-\\s#]*([A-Za-z0-9]{6,24})",
        RegexOption.IGNORE_CASE
    )

    private val ACCOUNT_LAST4_REGEX = Regex(
        "(?:a/c|acct?|account|card|ending(?:\\s+in)?|xx+|\\*+)\\s*(?:no\\.?\\s*)?(?:xx+|\\*+)?(\\d{4})\\b",
        RegexOption.IGNORE_CASE
    )

    private val MERCHANT_PATTERNS = listOf(
        Regex("(?:paid\\s+to|sent\\s+to|transferred\\s+to|towards|to\\s+vpa|to)\\s+([A-Za-z0-9][A-Za-z0-9 &._'\\-/@]{1,42}?)(?=\\s+(?:on|via|using|ref|utr|upi|from|avl|bal|a/c|acct|for|info|txnid|transaction|\\.)|$)", RegexOption.IGNORE_CASE),
        Regex("\\bat\\s+([A-Za-z0-9][A-Za-z0-9 &._'\\-]{1,42}?)(?=\\s+(?:on|via|using|ref|utr|upi|from|avl|bal|a/c|acct|for|info|\\.)|$)", RegexOption.IGNORE_CASE),
        Regex("(?:received\\s+from|credited\\s+by|from)\\s+([A-Za-z0-9][A-Za-z0-9 &._'\\-/@]{1,42}?)(?=\\s+(?:on|via|using|ref|utr|upi|into|in|to|avl|bal|a/c|acct|\\.)|$)", RegexOption.IGNORE_CASE)
    )

    private val DATE_DMY_NUMERIC = Regex("\\b(\\d{1,2})[-/](\\d{1,2})[-/](\\d{2,4})\\b")
    private val DATE_DMY_TEXT = Regex("\\b(\\d{1,2})[-\\s](Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*[-,\\s]*(\\d{2,4})?\\b", RegexOption.IGNORE_CASE)

    fun isBlockedMessage(text: String): Boolean {
        if (text.isBlank()) return true
        return SENSITIVE_BLOCK_REGEX.containsMatchIn(text) || NOISE_BLOCK_REGEX.containsMatchIn(text)
    }

    fun parse(
        rawText: String,
        detectionSource: DetectionSource,
        sourceApp: String,
        sourcePackage: String,
        receivedAtEpochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedTransactionCandidate? {
        val cleaned = rawText.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        if (isBlockedMessage(cleaned)) return null

        val type = TransactionClassifier.classifyType(cleaned) ?: return null
        val amountMatch = AMOUNT_REGEX.find(cleaned) ?: return null
        val rawSymbol = amountMatch.groups["symbol"]?.value.orEmpty()
        val rawValue = amountMatch.groups["value"]?.value.orEmpty()
        val amountMinor = MoneyFormatter.parseToMinorUnits(rawValue) ?: return null
        val currencyCode = normalizeCurrency(rawSymbol)

        val refId = REF_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.length >= 6 && it.any(Char::isDigit) }

        val last4 = ACCOUNT_LAST4_REGEX.find(cleaned)?.groupValues?.getOrNull(1).orEmpty()
        val merchant = extractMerchant(cleaned, sourceApp)
        val fallbackDate = Instant.ofEpochMilli(receivedAtEpochMillis).atZone(zoneId).toLocalDate()
        val occurredDate = extractDate(cleaned, fallbackDate) ?: fallbackDate
        val paymentMethod = TransactionClassifier.inferPaymentMethod(cleaned, sourceApp)
        val suggestedCategory = TransactionClassifier.suggestCategoryName(type, merchant, cleaned)

        val confidence = computeConfidence(
            hasExplicitType = true,
            hasRefId = refId != null,
            hasMerchant = merchant.isNotBlank() && !merchant.equals(sourceApp, ignoreCase = true),
            hasAccountLast4 = last4.isNotEmpty()
        )

        return ParsedTransactionCandidate(
            type = type,
            amountMinor = amountMinor,
            currencyCode = currencyCode,
            merchant = merchant.ifBlank { sourceApp },
            suggestedCategoryHint = suggestedCategory,
            paymentMethod = paymentMethod,
            accountLast4 = last4,
            referenceId = refId,
            detectionSource = detectionSource,
            sourceApp = sourceApp,
            sourcePackage = sourcePackage,
            confidence = confidence,
            occurredDate = occurredDate,
            occurredAtEpochMillis = receivedAtEpochMillis
        )
    }

    private fun normalizeCurrency(rawSymbol: String): String = when {
        rawSymbol.contains("₹") || rawSymbol.startsWith("rs", true) || rawSymbol.equals("inr", true) -> "INR"
        rawSymbol.contains("$") || rawSymbol.equals("usd", true) -> "USD"
        rawSymbol.contains("€") || rawSymbol.equals("eur", true) -> "EUR"
        rawSymbol.contains("£") || rawSymbol.equals("gbp", true) -> "GBP"
        else -> "INR"
    }

    private fun extractMerchant(text: String, fallback: String): String {
        for (pattern in MERCHANT_PATTERNS) {
            val match = pattern.find(text)?.groupValues?.getOrNull(1)?.trim() ?: continue
            val sanitized = match
                .trimEnd('.', ',', ':', ';', '-', ' ')
                .replace(Regex("\\s+"), " ")
            if (sanitized.length in 2..42 &&
                !sanitized.lowercase().startsWith("a/c") &&
                !sanitized.lowercase().startsWith("xx") &&
                !sanitized.lowercase().startsWith("your ")
            ) {
                return sanitized
            }
        }
        return fallback
    }

    private fun extractDate(text: String, fallbackDate: LocalDate): LocalDate? {
        DATE_DMY_NUMERIC.find(text)?.let { match ->
            val d = match.groupValues[1].toIntOrNull() ?: return@let
            val m = match.groupValues[2].toIntOrNull() ?: return@let
            val rawY = match.groupValues[3].toIntOrNull() ?: return@let
            val y = if (rawY < 100) 2000 + rawY else rawY
            runCatching { LocalDate.of(y, m, d) }.getOrNull()?.let { return it }
        }
        DATE_DMY_TEXT.find(text)?.let { match ->
            val d = match.groupValues[1].toIntOrNull() ?: return@let
            val monthAbbr = match.groupValues[2].lowercase(Locale.US).take(3)
            val month = MONTH_ABBR_MAP[monthAbbr] ?: return@let
            val rawY = match.groupValues[3].toIntOrNull()
            val y = when {
                rawY == null -> fallbackDate.year
                rawY < 100 -> 2000 + rawY
                else -> rawY
            }
            runCatching { LocalDate.of(y, month, d) }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun computeConfidence(
        hasExplicitType: Boolean,
        hasRefId: Boolean,
        hasMerchant: Boolean,
        hasAccountLast4: Boolean
    ): DetectionConfidence {
        var score = 0
        if (hasExplicitType) score += 1
        if (hasRefId) score += 2
        if (hasMerchant) score += 1
        if (hasAccountLast4) score += 1
        return when {
            score >= 4 -> DetectionConfidence.HIGH
            score >= 2 -> DetectionConfidence.MEDIUM
            else -> DetectionConfidence.LOW
        }
    }

    private val MONTH_ABBR_MAP: Map<String, Month> = mapOf(
        "jan" to Month.JANUARY,
        "feb" to Month.FEBRUARY,
        "mar" to Month.MARCH,
        "apr" to Month.APRIL,
        "may" to Month.MAY,
        "jun" to Month.JUNE,
        "jul" to Month.JULY,
        "aug" to Month.AUGUST,
        "sep" to Month.SEPTEMBER,
        "oct" to Month.OCTOBER,
        "nov" to Month.NOVEMBER,
        "dec" to Month.DECEMBER
    )

    @Suppress("unused")
    private val ISO_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
}
