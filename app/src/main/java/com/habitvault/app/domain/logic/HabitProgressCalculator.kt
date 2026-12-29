package com.habitvault.app.domain.logic

import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.model.MeasurableProgressSummary
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

object HabitProgressCalculator {

    /**
     * Calculates daily measurable progress summary for [habit] on [date].
     * Returns null for [HabitTrackingType.STANDARD] habits or invalid (<= 0) targets.
     * Excludes negative/zero entries and respects habit start date.
     */
    fun calculateDailySummary(
        habit: Habit,
        entries: List<HabitProgressEntry>,
        date: LocalDate
    ): MeasurableProgressSummary? {
        if (!habit.trackingType.isMeasurable) return null
        val target = habit.targetValueScaled ?: return null
        if (target <= 0L) return null

        val matchingEntries = if (date.isBefore(habit.startDate)) {
            emptyList()
        } else {
            entries.filter { it.habitId == habit.id && it.date == date && it.valueScaled > 0L }
        }

        val totalScaled = matchingEntries.fold(0L) { acc, entry ->
            try {
                Math.addExact(acc, entry.valueScaled)
            } catch (_: ArithmeticException) {
                Long.MAX_VALUE
            }
        }

        val rawPercent = BigDecimal.valueOf(totalScaled)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(target), 0, RoundingMode.HALF_UP)
            .toInt()
            .coerceAtLeast(0)

        val unit = if (habit.trackingType == HabitTrackingType.DURATION) "min" else habit.targetUnit
        return MeasurableProgressSummary(
            trackingType = habit.trackingType,
            targetValueScaled = target,
            currentTotalScaled = totalScaled,
            unit = unit,
            rawPercent = rawPercent,
            clampedPercent = rawPercent.coerceIn(0, 100),
            isTargetReached = totalScaled >= target,
            isOverachieved = totalScaled > target,
            entryCount = matchingEntries.size
        )
    }

    /**
     * Returns true if a measurable habit has met or exceeded its daily target on [date].
     */
    fun isTargetMetOnDate(
        habit: Habit,
        totalScaledValue: Long
    ): Boolean {
        if (!habit.trackingType.isMeasurable) return false
        val target = habit.targetValueScaled ?: return false
        return target > 0L && totalScaledValue >= target
    }
}
