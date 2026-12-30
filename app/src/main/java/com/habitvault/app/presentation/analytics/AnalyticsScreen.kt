package com.habitvault.app.presentation.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceOverview
import com.habitvault.app.domain.finance.InsightTone
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.model.AnalyticsOverview
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.ArchivedHabitSummary
import com.habitvault.app.domain.model.HabitAnalytics
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.AnimatedPercentText
import com.habitvault.app.presentation.common.AnimatedProgressRing
import com.habitvault.app.presentation.common.AnimatedSection
import com.habitvault.app.presentation.common.BentoCard
import com.habitvault.app.presentation.common.DonutSlice
import com.habitvault.app.presentation.common.FinanceDonutChart
import com.habitvault.app.presentation.common.HabitIconBadge
import com.habitvault.app.presentation.common.IncomeExpenseBarChart
import com.habitvault.app.presentation.common.IncomeExpenseMonthPoint
import com.habitvault.app.presentation.common.ModernEmptyState
import com.habitvault.app.presentation.common.StreakStatChip
import com.habitvault.app.presentation.common.WeeklyHistoryStrip
import com.habitvault.app.presentation.common.toAccentColor
import com.habitvault.app.presentation.theme.HvAmber
import com.habitvault.app.presentation.theme.HvCoral
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvIndigo
import com.habitvault.app.presentation.theme.HvPurple
import com.habitvault.app.presentation.theme.HvTeal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ShortDayMonthFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val MonthYearFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

enum class AnalyticsSectionTab(val label: String) {
    COMBINED("Combined"),
    HABITS("Habits"),
    MONEY("Money")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    uiState: AnalyticsUiState,
    onSelectPeriodType: (AnalyticsPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectTrendBar: (Int?) -> Unit = {},
    onPreviousHeatmapMonth: () -> Unit = {},
    onNextHeatmapMonth: () -> Unit = {},
    onSelectCalendarDate: (LocalDate) -> Unit = {},
    onUnarchiveHabit: (Long) -> Unit = {},
    financeOverview: FinanceOverview? = null,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableStateOf(AnalyticsSectionTab.COMBINED) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = stringResource(R.string.nav_analytics),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 8.dp,
                bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (financeOverview != null) {
                item(key = "section_toggle") {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AnalyticsSectionTab.entries.forEachIndexed { index, tab ->
                            SegmentedButton(
                                selected = selectedSection == tab,
                                onClick = { selectedSection = tab },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AnalyticsSectionTab.entries.size
                                )
                            ) { Text(tab.label, maxLines = 1) }
                        }
                    }
                }
            }

            if (selectedSection == AnalyticsSectionTab.MONEY && financeOverview != null) {
                item(key = "money_analytics") {
                    MoneyAnalyticsContent(overview = financeOverview)
                }
                return@LazyColumn
            }

            if (selectedSection == AnalyticsSectionTab.COMBINED && financeOverview != null) {
                item(key = "combined_analytics") {
                    CombinedAnalyticsContent(
                        habitOverview = uiState.overview,
                        financeOverview = financeOverview
                    )
                }
                return@LazyColumn
            }

            item(key = "period_toggle") {
                val options = listOf(
                    AnalyticsPeriodType.WEEK to stringResource(R.string.analytics_period_week),
                    AnalyticsPeriodType.MONTH to stringResource(R.string.analytics_period_month)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (type, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size
                            ),
                            selected = uiState.periodType == type,
                            onClick = { onSelectPeriodType(type) }
                        ) {
                            Text(text = label, maxLines = 1)
                        }
                    }
                }
            }

            when {
                uiState.isLoading -> {
                    item(key = "loading") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(text = stringResource(R.string.analytics_loading))
                            }
                        }
                    }
                }

                uiState.errorMessage != null -> {
                    item(key = "error") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            )
                        ) {
                            Text(
                                text = uiState.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                uiState.overview != null -> {
                    val overview = uiState.overview
                    item(key = "period_nav") {
                        PeriodNavigatorBar(
                            label = formatPeriodLabel(
                                periodType = overview.periodType,
                                start = overview.periodStart,
                                end = overview.periodEnd
                            ),
                            canGoNext = uiState.canGoNext,
                            onPrevious = onPreviousPeriod,
                            onNext = onNextPeriod
                        )
                    }

                    item(key = "overview") {
                        AnalyticsOverviewCard(overview = overview)
                    }

                    if (overview.habitAnalytics.isEmpty()) {
                        item(key = "empty") {
                            AnimatedSection(index = 1) {
                                ModernEmptyState(
                                    iconRes = R.drawable.ic_nav_analytics,
                                    title = stringResource(R.string.analytics_empty_title),
                                    body = stringResource(R.string.analytics_empty_body)
                                )
                            }
                        }
                    } else {
                        item(key = "trend_chart") {
                            CompletionTrendChartCard(
                                periodType = uiState.periodType,
                                points = uiState.trendPoints,
                                selectedIndex = uiState.selectedTrendIndex,
                                onSelectBar = onSelectTrendBar,
                                hasFlexibleWeeklyHabits = overview.habitAnalytics.any {
                                    it.habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY
                                }
                            )
                        }

                        if (uiState.categoryBreakdown.isNotEmpty()) {
                            item(key = "category_breakdown") {
                                CategoryBreakdownCard(categories = uiState.categoryBreakdown)
                            }
                        }

                        item(key = "calendar_heatmap") {
                            CalendarHeatmapCard(
                                month = uiState.heatmapMonth,
                                cells = uiState.calendarCells,
                                selectedCell = uiState.selectedCalendarCell,
                                today = overview.today,
                                canGoNextMonth = uiState.canGoNextHeatmapMonth,
                                onPreviousMonth = onPreviousHeatmapMonth,
                                onNextMonth = onNextHeatmapMonth,
                                onSelectDate = onSelectCalendarDate
                            )
                        }

                        item(key = "breakdown_header") {
                            Text(
                                text = stringResource(R.string.analytics_habit_breakdown_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        items(
                            items = overview.habitAnalytics,
                            key = { it.habit.id }
                        ) { item ->
                            HabitAnalyticsCard(item = item)
                        }
                    }

                    if (overview.archivedHabits.isNotEmpty()) {
                        item(key = "archived_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.analytics_archived_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.analytics_archived_hint),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(
                            items = overview.archivedHabits,
                            key = { "archived_${it.habit.id}" }
                        ) { archived ->
                            ArchivedHabitRow(
                                item = archived,
                                onUnarchive = { onUnarchiveHabit(archived.habit.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodNavigatorBar(
    label: String,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrevious) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = stringResource(R.string.cd_previous_period)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = onNext, enabled = canGoNext) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.cd_next_period)
                )
            }
        }
    }
}

@Composable
private fun AnalyticsOverviewCard(overview: AnalyticsOverview) {
    val targetFraction = ((overview.periodCompletionPercent ?: 0) / 100f).coerceIn(0f, 1f)
    val includesFutureDays = overview.periodEnd.isAfter(overview.today)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedProgressRing(
                    progressFraction = targetFraction,
                    percent = overview.periodCompletionPercent,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    size = 86.dp,
                    strokeWidth = 9.dp,
                    subtitle = if (overview.totalPeriodExpected > 0) {
                        "${overview.totalPeriodCompletions}/${overview.totalPeriodExpected}"
                    } else {
                        null
                    }
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.analytics_completion_rate_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            R.string.analytics_completed_of_expected,
                            overview.totalPeriodCompletions,
                            overview.totalPeriodExpected
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (includesFutureDays) {
                        Text(
                            text = "Current period — upcoming days are excluded",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverviewMetricTile(
                    label = stringResource(R.string.analytics_consistency_30d_label),
                    value = formatPercent(overview.overallConsistencyPercent),
                    modifier = Modifier.weight(1f)
                )
                OverviewMetricTile(
                    label = stringResource(R.string.analytics_best_current_label),
                    value = overview.bestCurrentStreak.toString(),
                    modifier = Modifier.weight(1f)
                )
                OverviewMetricTile(
                    label = stringResource(R.string.analytics_best_longest_label),
                    value = overview.bestLongestStreak.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OverviewMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HabitAnalyticsCard(item: HabitAnalytics) {
    val habit = item.habit
    val accent = habit.color.toAccentColor()
    val unitSuffix = if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) "wk" else "d"
    val periodPercent = item.periodMetrics.completionPercent

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HabitIconBadge(icon = habit.icon, color = habit.color, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${habit.categoryName} • ${habit.frequency.displayLabel()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatPercent(periodPercent),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { ((periodPercent ?: 0) / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = accent.copy(alpha = 0.16f),
                strokeCap = StrokeCap.Round
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.analytics_completed_of_expected,
                    item.periodMetrics.completedCount,
                    item.periodMetrics.expectedCount
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StreakStatChip(
                    label = stringResource(R.string.label_current_streak),
                    valueText = "${item.currentStreak}$unitSuffix",
                    accentColor = accent
                )
                StreakStatChip(
                    label = stringResource(R.string.label_longest_streak),
                    valueText = "${item.longestStreak}$unitSuffix",
                    accentColor = accent
                )
                StreakStatChip(
                    label = stringResource(R.string.analytics_consistency_short),
                    valueText = formatPercent(item.consistency30DayPercent),
                    accentColor = accent
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            WeeklyHistoryStrip(
                history = item.weeklyHistory,
                accentColor = accent
            )
        }
    }
}

@Composable
private fun ArchivedHabitRow(
    item: ArchivedHabitSummary,
    onUnarchive: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.habit.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.habit.categoryName} • " + stringResource(
                        R.string.analytics_archived_summary,
                        item.totalValidCompletions,
                        item.longestStreak
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onUnarchive) {
                Icon(
                    painter = painterResource(R.drawable.ic_unarchive),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = stringResource(R.string.action_restore))
            }
        }
    }
}

@Composable
private fun MoneyAnalyticsContent(overview: FinanceOverview) {
    val palette = listOf(HvIndigo, HvCoral, HvEmerald, HvTeal, HvAmber, HvPurple)
    val summary = overview.monthSummary
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BentoCard(modifier = Modifier.fillMaxWidth()) {
            Text("Spending by Category", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            if (summary.spendByCategory.isEmpty()) {
                Text(
                    "No expenses recorded this month yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val slices = summary.spendByCategory.mapIndexed { idx, s ->
                    DonutSlice(
                        label = s.categoryName,
                        value = s.netSpendMinor,
                        valueFormatted = MoneyFormatter.formatCompact(s.netSpendMinor),
                        color = palette[idx % palette.size]
                    )
                }
                FinanceDonutChart(
                    slices = slices,
                    centerLabel = "NET SPENT",
                    centerValue = MoneyFormatter.formatCompact(summary.netExpenseMinor)
                )
            }
        }
        BentoCard(modifier = Modifier.fillMaxWidth()) {
            Text("6-Month Cashflow", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            IncomeExpenseBarChart(
                points = overview.sixMonthTrend.map {
                    IncomeExpenseMonthPoint(it.label, it.incomeMinor, it.netExpenseMinor)
                }
            )
        }
        BentoCard(modifier = Modifier.fillMaxWidth()) {
            Text("Savings Summary", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Confirmed: ${MoneyFormatter.format(overview.totalConfirmedSavingsMinor)} • From habits: ${MoneyFormatter.format(overview.totalHabitRewardSavingsMinor)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (summary.refundMinor > 0L || summary.transferMinor > 0L) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Refunds netted: ${MoneyFormatter.format(summary.refundMinor)} • Transfers excluded: ${MoneyFormatter.format(summary.transferMinor)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HvTeal
                )
            }
        }
    }
}

@Composable
private fun CombinedAnalyticsContent(
    habitOverview: AnalyticsOverview?,
    financeOverview: FinanceOverview
) {
    val insights = FinanceAnalyticsCalculator.buildCombinedInsights(
        habitConsistencyPercent = habitOverview?.overallConsistencyPercent,
        bestCurrentStreak = habitOverview?.bestCurrentStreak ?: 0,
        financeOverview = financeOverview
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BentoCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                Text("Habit Rhythm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatPercent(habitOverview?.overallConsistencyPercent),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                    color = HvIndigo
                )
                Text("30d consistency", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BentoCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
                Text("Savings Rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatPercent(financeOverview.monthSummary.savingsRatePercent),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                    color = HvEmerald
                )
                Text("This month", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
            Text("Habit-Linked Savings", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = MoneyFormatter.format(financeOverview.totalHabitRewardSavingsMinor),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = HvTeal
            )
            if (financeOverview.pendingHabitRewardCount > 0) {
                Text(
                    text = "${financeOverview.pendingHabitRewardCount} reward(s) awaiting approval in Money Vault",
                    style = MaterialTheme.typography.labelSmall,
                    color = HvAmber
                )
            }
        }
        insights.forEach { insight ->
            val accent = when (insight.tone) {
                InsightTone.POSITIVE -> HvEmerald
                InsightTone.WARNING -> HvCoral
                InsightTone.INFO -> HvIndigo
            }
            BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Text(insight.title, style = MaterialTheme.typography.titleSmall, color = accent)
                Spacer(modifier = Modifier.height(4.dp))
                Text(insight.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun formatPercent(value: Int?): String = if (value == null) "—" else "$value%"

private fun formatPeriodLabel(
    periodType: AnalyticsPeriodType,
    start: LocalDate,
    end: LocalDate
): String = when (periodType) {
    AnalyticsPeriodType.WEEK ->
        "${start.format(ShortDayMonthFormatter)} – ${end.format(ShortDayMonthFormatter)}"
    AnalyticsPeriodType.MONTH ->
        start.format(MonthYearFormatter)
}
