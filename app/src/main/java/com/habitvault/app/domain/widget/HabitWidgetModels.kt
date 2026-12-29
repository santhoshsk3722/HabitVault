package com.habitvault.app.domain.widget

import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequencyType
import java.time.LocalDate

data class WidgetHabitItem(
    val habitId: Long,
    val name: String,
    val categoryName: String,
    val color: HabitColor,
    val isCompletedToday: Boolean,
    val frequencyType: HabitFrequencyType,
    val completedThisWeek: Int,
    val weeklyTargetCount: Int
)

data class WidgetSnapshot(
    val date: LocalDate,
    val completedCount: Int,
    val totalCount: Int,
    val completionPercent: Int,
    val habits: List<WidgetHabitItem>,
    val errorMessage: String? = null
)

interface HabitWidgetUpdater {
    fun requestRefresh()
    suspend fun refreshAllNow()
    suspend fun flushPendingRefresh() = refreshAllNow()
    fun scheduleMidnightRefresh()
    fun cancelMidnightRefresh()
}
