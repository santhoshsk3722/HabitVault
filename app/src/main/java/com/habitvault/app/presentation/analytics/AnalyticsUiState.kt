package com.habitvault.app.presentation.analytics

import com.habitvault.app.domain.model.AnalyticsOverview
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.CalendarDayCell
import com.habitvault.app.domain.model.CategoryAnalyticsItem
import com.habitvault.app.domain.model.TrendBarPoint
import java.time.LocalDate
import java.time.YearMonth

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val periodType: AnalyticsPeriodType = AnalyticsPeriodType.WEEK,
    val anchorDate: LocalDate = LocalDate.now(),
    val canGoNext: Boolean = false,
    val overview: AnalyticsOverview? = null,
    val trendPoints: List<TrendBarPoint> = emptyList(),
    val selectedTrendIndex: Int? = null,
    val heatmapMonth: YearMonth = YearMonth.now(),
    val canGoNextHeatmapMonth: Boolean = false,
    val calendarCells: List<CalendarDayCell> = emptyList(),
    val selectedCalendarDate: LocalDate? = null,
    val categoryBreakdown: List<CategoryAnalyticsItem> = emptyList(),
    val errorMessage: String? = null
) {
    val selectedCalendarCell: CalendarDayCell?
        get() = selectedCalendarDate?.let { target ->
            calendarCells.firstOrNull { it.date == target }
        }
}
