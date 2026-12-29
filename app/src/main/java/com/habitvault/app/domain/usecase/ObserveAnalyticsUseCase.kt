package com.habitvault.app.domain.usecase

import com.habitvault.app.domain.logic.HabitAnalyticsVisualsCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.AnalyticsVisualBundle
import com.habitvault.app.domain.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

class ObserveAnalyticsUseCase(
    private val habitRepository: HabitRepository
) {
    operator fun invoke(
        periodType: AnalyticsPeriodType,
        anchorDate: LocalDate,
        heatmapMonth: YearMonth = YearMonth.from(anchorDate),
        today: LocalDate
    ): Flow<AnalyticsVisualBundle> = combine(
        habitRepository.observeAllHabits(),
        habitRepository.observeAllCompletionLogs()
    ) { habits, logs ->
        val logsByHabit = logs.groupBy(
            keySelector = { it.habitId },
            valueTransform = { it.date }
        ).mapValues { (_, dates) -> dates.toSet() }

        HabitAnalyticsVisualsCalculator.buildVisualBundle(
            habits = habits,
            completedDatesByHabit = logsByHabit,
            periodType = periodType,
            anchorDate = anchorDate,
            heatmapMonth = heatmapMonth,
            today = today
        )
    }
}
