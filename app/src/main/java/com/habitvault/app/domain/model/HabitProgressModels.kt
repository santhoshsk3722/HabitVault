package com.habitvault.app.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.time.LocalDate

enum class HabitTrackingType(val key: String, val label: String) {
    STANDARD("STANDARD", "Standard"),
    NUMERIC("NUMERIC", "Numeric"),
    DURATION("DURATION", "Duration");

    val isMeasurable: Boolean get() = this != STANDARD

    companion object {
        fun fromKey(key: String?): HabitTrackingType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: STANDARD
    }
}

/**
 * Represents a single progress entry recorded for a measurable habit on a calendar date.
 *
 * Precision strategy (no floating-point drift):
 * - [HabitTrackingType.NUMERIC]: [valueScaled] stores exact value * [NUMERIC_SCALE] (1_000L, 3 decimal places).
 * - [HabitTrackingType.DURATION]: [valueScaled] stores exact elapsed seconds.
 */
data class HabitProgressEntry(
    val id: Long,
    val habitId: Long,
    val date: LocalDate,
    val valueScaled: Long,
    val note: String,
    val createdAtEpochMillis: Long
)

data class MeasurableProgressSummary(
    val trackingType: HabitTrackingType,
    val targetValueScaled: Long,
    val currentTotalScaled: Long,
    val unit: String,
    val rawPercent: Int, // Can exceed 100% for overachievement.
    val clampedPercent: Int, // Clamped 0..100 for progress bars.
    val isTargetReached: Boolean,
    val isOverachieved: Boolean,
    val entryCount: Int
)

object HabitProgressFormat {
    const val NUMERIC_SCALE: Long = 1_000L
    const val SECONDS_PER_MINUTE: Long = 60L

    val COMMON_NUMERIC_UNITS: List<String> = listOf("ml", "L", "pages", "steps", "min", "₹", "reps", "km")

    /**
     * Parses a user-entered decimal string (e.g. "2000", "2.5", "500.50") into exact scaled milli-units.
     * Rejects negative, zero, non-numeric, or overflow inputs.
     */
    fun parseNumericToScaled(raw: String): Long? {
        val cleaned = raw.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd <= BigDecimal.ZERO) return null
            val scaled = bd.multiply(BigDecimal.valueOf(NUMERIC_SCALE))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            scaled.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses a user-entered duration in minutes (supports decimals like "1.5" = 90s) into exact whole seconds.
     */
    fun parseDurationMinutesToSeconds(rawMinutes: String): Long? {
        val cleaned = rawMinutes.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            if (bd <= BigDecimal.ZERO) return null
            val seconds = bd.multiply(BigDecimal.valueOf(SECONDS_PER_MINUTE))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            seconds.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        }
    }

    fun formatScaledValue(trackingType: HabitTrackingType, valueScaled: Long, unit: String = ""): String {
        val safe = valueScaled.coerceAtLeast(0L)
        return when (trackingType) {
            HabitTrackingType.STANDARD -> ""
            HabitTrackingType.DURATION -> formatSecondsHuman(safe)
            HabitTrackingType.NUMERIC -> {
                val bd = BigDecimal.valueOf(safe).divide(BigDecimal.valueOf(NUMERIC_SCALE))
                    .stripTrailingZeros()
                val num = DecimalFormat("#,##0.###").format(bd)
                when {
                    unit.isBlank() -> num
                    unit == "₹" || unit == "$" || unit == "€" -> "$unit$num"
                    else -> "$num $unit"
                }
            }
        }
    }

    fun formatScaledInput(trackingType: HabitTrackingType, valueScaled: Long): String {
        val safe = valueScaled.coerceAtLeast(0L)
        return when (trackingType) {
            HabitTrackingType.STANDARD -> ""
            HabitTrackingType.DURATION -> {
                BigDecimal.valueOf(safe)
                    .divide(BigDecimal.valueOf(SECONDS_PER_MINUTE), 2, RoundingMode.HALF_UP)
                    .stripTrailingZeros()
                    .toPlainString()
            }
            HabitTrackingType.NUMERIC -> {
                BigDecimal.valueOf(safe)
                    .divide(BigDecimal.valueOf(NUMERIC_SCALE))
                    .stripTrailingZeros()
                    .toPlainString()
            }
        }
    }

    fun formatSecondsHuman(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3_600L
        val minutes = (safe % 3_600L) / 60L
        val seconds = safe % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            minutes > 0L && seconds > 0L -> "${minutes}m ${seconds}s"
            minutes > 0L -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    fun formatTimerClock(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3_600L
        val minutes = (safe % 3_600L) / 60L
        val seconds = safe % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}
