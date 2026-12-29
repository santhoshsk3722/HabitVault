package com.habitvault.app.presentation.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.logic.HabitAnalyticsCalculator
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.time.CurrentDateProvider
import com.habitvault.app.domain.usecase.ObserveAnalyticsUseCase
import com.habitvault.app.domain.usecase.SetHabitArchivedUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(
    private val observeAnalyticsUseCase: ObserveAnalyticsUseCase,
    private val currentDateProvider: CurrentDateProvider,
    private val setHabitArchivedUseCase: SetHabitArchivedUseCase? = null
) : ViewModel() {

    private val initialToday = currentDateProvider.currentDate.value
    private val periodTypeFlow = MutableStateFlow(AnalyticsPeriodType.WEEK)
    private val anchorDateFlow = MutableStateFlow(initialToday)
    private val heatmapMonthFlow = MutableStateFlow(YearMonth.from(initialToday))
    private val selectedCalendarDateFlow = MutableStateFlow<LocalDate?>(initialToday)
    private val selectedTrendIndexFlow = MutableStateFlow<Int?>(null)

    init {
        viewModelScope.launch {
            var lastToday = initialToday
            currentDateProvider.currentDate.collect { newToday ->
                val period = periodTypeFlow.value
                val (_, currentPeriodEnd) = HabitAnalyticsCalculator.periodBounds(period, lastToday)
                val (_, selectedPeriodEnd) = HabitAnalyticsCalculator.periodBounds(period, anchorDateFlow.value)
                val lastMonth = YearMonth.from(lastToday)
                val currentMonth = YearMonth.from(newToday)
                if (selectedPeriodEnd == currentPeriodEnd) {
                    anchorDateFlow.value = newToday
                }
                if (heatmapMonthFlow.value == lastMonth && currentMonth != lastMonth) {
                    heatmapMonthFlow.value = currentMonth
                }
                if (selectedCalendarDateFlow.value == lastToday) {
                    selectedCalendarDateFlow.value = newToday
                }
                lastToday = newToday
            }
        }
    }

    private data class QueryParams(
        val periodType: AnalyticsPeriodType,
        val anchorDate: LocalDate,
        val heatmapMonth: YearMonth,
        val today: LocalDate
    )

    private val visualBundleFlow = combine(
        periodTypeFlow,
        anchorDateFlow,
        heatmapMonthFlow,
        currentDateProvider.currentDate
    ) { periodType, anchorDate, heatmapMonth, today ->
        val safeAnchor = if (anchorDate.isAfter(today)) today else anchorDate
        val currentMonth = YearMonth.from(today)
        val safeMonth = if (heatmapMonth.isAfter(currentMonth)) currentMonth else heatmapMonth
        QueryParams(
            periodType = periodType,
            anchorDate = safeAnchor,
            heatmapMonth = safeMonth,
            today = today
        )
    }.flatMapLatest { params ->
        observeAnalyticsUseCase(
            periodType = params.periodType,
            anchorDate = params.anchorDate,
            heatmapMonth = params.heatmapMonth,
            today = params.today
        ).map { bundle -> params to bundle }
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        visualBundleFlow,
        selectedCalendarDateFlow,
        selectedTrendIndexFlow
    ) { (params, bundle), selectedDate, selectedTrendIdx ->
        val (_, currentPeriodEnd) = HabitAnalyticsCalculator.periodBounds(
            params.periodType,
            params.today
        )
        AnalyticsUiState(
            isLoading = false,
            periodType = params.periodType,
            anchorDate = params.anchorDate,
            canGoNext = bundle.overview.periodEnd.isBefore(currentPeriodEnd),
            overview = bundle.overview,
            trendPoints = bundle.trendPoints,
            selectedTrendIndex = selectedTrendIdx?.takeIf { it in bundle.trendPoints.indices },
            heatmapMonth = bundle.heatmapMonth,
            canGoNextHeatmapMonth = bundle.canGoNextHeatmapMonth,
            calendarCells = bundle.calendarCells,
            selectedCalendarDate = selectedDate,
            categoryBreakdown = bundle.categoryBreakdown
        )
    }
        .catch { throwable ->
            emit(
                AnalyticsUiState(
                    isLoading = false,
                    periodType = periodTypeFlow.value,
                    anchorDate = anchorDateFlow.value,
                    heatmapMonth = heatmapMonthFlow.value,
                    errorMessage = throwable.message ?: "Unable to load analytics."
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AnalyticsUiState(
                isLoading = true,
                periodType = AnalyticsPeriodType.WEEK,
                anchorDate = initialToday,
                heatmapMonth = YearMonth.from(initialToday),
                selectedCalendarDate = initialToday
            )
        )

    fun selectPeriodType(periodType: AnalyticsPeriodType) {
        if (periodTypeFlow.value == periodType) return
        periodTypeFlow.value = periodType
        anchorDateFlow.value = currentDateProvider.currentDate.value
        selectedTrendIndexFlow.value = null
    }

    fun selectPreviousPeriod() {
        val current = anchorDateFlow.value
        anchorDateFlow.value = when (periodTypeFlow.value) {
            AnalyticsPeriodType.WEEK -> current.minusWeeks(1)
            AnalyticsPeriodType.MONTH -> current.minusMonths(1)
        }
        selectedTrendIndexFlow.value = null
    }

    fun selectNextPeriod() {
        val today = currentDateProvider.currentDate.value
        val period = periodTypeFlow.value
        val nextAnchor = when (period) {
            AnalyticsPeriodType.WEEK -> anchorDateFlow.value.plusWeeks(1)
            AnalyticsPeriodType.MONTH -> anchorDateFlow.value.plusMonths(1)
        }
        val (_, currentEnd) = HabitAnalyticsCalculator.periodBounds(period, today)
        val (_, nextEnd) = HabitAnalyticsCalculator.periodBounds(period, nextAnchor)
        anchorDateFlow.value = if (nextEnd.isAfter(currentEnd)) today else nextAnchor
        selectedTrendIndexFlow.value = null
    }

    fun selectTrendBar(index: Int?) {
        selectedTrendIndexFlow.value = if (selectedTrendIndexFlow.value == index) null else index
    }

    fun selectPreviousHeatmapMonth() {
        val previous = heatmapMonthFlow.value.minusMonths(1)
        heatmapMonthFlow.value = previous
        selectedCalendarDateFlow.value = null
    }

    fun selectNextHeatmapMonth() {
        val currentMonth = YearMonth.from(currentDateProvider.currentDate.value)
        val next = heatmapMonthFlow.value.plusMonths(1)
        heatmapMonthFlow.value = if (next.isAfter(currentMonth)) currentMonth else next
        selectedCalendarDateFlow.value = null
    }

    fun selectCalendarDate(date: LocalDate) {
        selectedCalendarDateFlow.value = date
        val cellMonth = YearMonth.from(date)
        val currentMonth = YearMonth.from(currentDateProvider.currentDate.value)
        if (cellMonth != heatmapMonthFlow.value && !cellMonth.isAfter(currentMonth)) {
            heatmapMonthFlow.value = cellMonth
        }
    }

    fun unarchiveHabit(habitId: Long) {
        val useCase = setHabitArchivedUseCase ?: return
        viewModelScope.launch {
            useCase(habitId, archived = false)
        }
    }

    class Factory(
        private val observeAnalyticsUseCase: ObserveAnalyticsUseCase,
        private val currentDateProvider: CurrentDateProvider,
        private val setHabitArchivedUseCase: SetHabitArchivedUseCase? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AnalyticsViewModel::class.java)) {
                return AnalyticsViewModel(
                    observeAnalyticsUseCase = observeAnalyticsUseCase,
                    currentDateProvider = currentDateProvider,
                    setHabitArchivedUseCase = setHabitArchivedUseCase
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
