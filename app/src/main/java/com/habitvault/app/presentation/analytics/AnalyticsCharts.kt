package com.habitvault.app.presentation.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.model.AnalyticsPeriodType
import com.habitvault.app.domain.model.CalendarDayCell
import com.habitvault.app.domain.model.CategoryAnalyticsItem
import com.habitvault.app.domain.model.TrendBarPoint
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.LocalMotionConfig
import com.habitvault.app.presentation.common.MotionSpec
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val MonthHeaderFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val FullShortDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())

@Composable
fun CompletionTrendChartCard(
    periodType: AnalyticsPeriodType,
    points: List<TrendBarPoint>,
    selectedIndex: Int?,
    onSelectBar: (Int) -> Unit,
    hasFlexibleWeeklyHabits: Boolean = false,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val mutedTrack = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val outline = MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (periodType == AnalyticsPeriodType.WEEK) {
                    stringResource(R.string.analytics_trend_chart_week_title)
                } else {
                    stringResource(R.string.analytics_trend_chart_month_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.analytics_trend_tap_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                points.forEachIndexed { index, point ->
                    val isSelected = selectedIndex == index
                    val barColor = when {
                        point.isFuture -> mutedTrack
                        point.expectedCount == 0 -> mutedTrack
                        else -> primary
                    }
                    val motion = LocalMotionConfig.current
                    val targetFraction = if (point.isFuture || point.expectedCount == 0) {
                        0f
                    } else {
                        ((point.completionPercent ?: 0) / 100f).coerceIn(0f, 1f)
                    }
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = motion.progressTween(),
                        label = "trendBar_$index"
                    )
                    val a11yDescription = when {
                        point.isFuture -> "${point.detailLabel}: upcoming future day"
                        point.expectedCount == 0 && point.flexibleCompletedCount > 0 ->
                            "${point.detailLabel}: ${point.flexibleCompletedCount} flexible completed"
                        point.expectedCount == 0 -> "${point.detailLabel}: no completions expected"
                        point.flexibleCompletedCount > 0 ->
                            "${point.detailLabel}: ${point.completedCount} of ${point.expectedCount}, ${point.completionPercent}%, plus ${point.flexibleCompletedCount} flexible"
                        else -> "${point.detailLabel}: ${point.completedCount} of ${point.expectedCount}, ${point.completionPercent}%"
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectBar(index) }
                            .semantics { contentDescription = a11yDescription }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = when {
                                point.isFuture -> "·"
                                point.completionPercent == null -> "—"
                                else -> "${point.completionPercent}%"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                point.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(104.dp)
                        ) {
                            val corner = CornerRadius(size.width / 2f, size.width / 2f)
                            if (point.isFuture) {
                                // Future days are rendered as hollow dashed outlines so they
                                // never look like zero-completion or completed historical bars.
                                drawRoundRect(
                                    color = mutedTrack.copy(alpha = 0.85f),
                                    topLeft = Offset.Zero,
                                    size = size,
                                    cornerRadius = corner,
                                    style = Stroke(
                                        width = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                    )
                                )
                            } else {
                                drawRoundRect(
                                    color = if (point.expectedCount == 0) mutedTrack else trackColor,
                                    topLeft = Offset.Zero,
                                    size = size,
                                    cornerRadius = corner
                                )
                                if (animatedFraction > 0f && point.expectedCount > 0) {
                                    val barHeight = (size.height * animatedFraction).coerceAtLeast(size.width)
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(0f, size.height - barHeight),
                                        size = Size(size.width, barHeight),
                                        cornerRadius = corner
                                    )
                                }
                            }
                            if (isSelected) {
                                drawRoundRect(
                                    color = outline,
                                    topLeft = Offset.Zero,
                                    size = size,
                                    cornerRadius = corner,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = point.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.onSurface
                                point.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            selectedIndex?.let { idx ->
                points.getOrNull(idx)?.let { point ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = point.detailLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    point.isFuture -> stringResource(R.string.analytics_trend_future)
                                    point.expectedCount == 0 && point.flexibleCompletedCount > 0 ->
                                        stringResource(R.string.analytics_trend_flexible_only, point.flexibleCompletedCount)
                                    point.expectedCount == 0 -> stringResource(R.string.analytics_trend_not_due)
                                    point.flexibleCompletedCount > 0 ->
                                        "${point.completedCount}/${point.expectedCount} (${point.completionPercent}%) • +${point.flexibleCompletedCount} flexible"
                                    else -> "${point.completedCount}/${point.expectedCount} (${point.completionPercent}%)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (points.any { it.isFuture }) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Dashed outlines mark upcoming days not yet included in totals.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (periodType == AnalyticsPeriodType.WEEK && hasFlexibleWeeklyHabits) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.analytics_trend_flexible_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CategoryBreakdownCard(
    categories: List<CategoryAnalyticsItem>,
    modifier: Modifier = Modifier
) {
    if (categories.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.analytics_category_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            categories.forEach { category ->
                val percentText = category.completionPercent?.let { "$it%" } ?: "—"
                val progressFraction = ((category.completionPercent ?: 0) / 100f).coerceIn(0f, 1f)
                val barColor = if (category.isBestPerforming) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.secondary
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = category.categoryName,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (category.isBestPerforming) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.analytics_category_best_badge),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = percentText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = barColor
                        )
                    }
                    AnimatedHabitProgressBar(
                        progressFraction = progressFraction,
                        color = barColor,
                        trackColor = barColor.copy(alpha = 0.16f),
                        height = 7.dp
                    )
                    Text(
                        text = "${category.completedCount}/${category.expectedCount} • " +
                            stringResource(R.string.analytics_category_habit_count, category.habitCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun CalendarHeatmapCard(
    month: YearMonth,
    cells: List<CalendarDayCell>,
    selectedCell: CalendarDayCell?,
    today: LocalDate,
    canGoNextMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val baseEmpty = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val outsideAlpha = 0.35f

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.analytics_heatmap_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_left),
                            contentDescription = stringResource(R.string.cd_previous_period)
                        )
                    }
                    Text(
                        text = month.format(MonthHeaderFormatter),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onNextMonth, enabled = canGoNextMonth) {
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = stringResource(R.string.cd_next_period)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Weekday header row (Mon - Sun)
            Row(modifier = Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { day ->
                    Text(
                        text = day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 7-column calendar weeks
            val weeks = cells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                weeks.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        week.forEach { cell ->
                            val isSelected = selectedCell?.date == cell.date
                            val isToday = cell.date == today
                            val fillColor = heatmapCellColor(
                                intensityLevel = cell.intensityLevel,
                                primary = primary,
                                emptyColor = baseEmpty,
                                dim = !cell.inCurrentMonth || cell.isFuture || cell.isBeforeAllStarts,
                                outsideAlpha = outsideAlpha
                            )
                            val textColor = when {
                                !cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                cell.intensityLevel >= 3 -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            val a11yText = buildString {
                                append(cell.date.format(FullShortDateFormatter))
                                when {
                                    cell.isFuture -> append(", future date")
                                    cell.isBeforeAllStarts -> append(", before habit start dates")
                                    cell.expectedCount == 0 && cell.offDayCompletedHabits.isNotEmpty() ->
                                        append(", ${cell.offDayCompletedHabits.size} off-day completed")
                                    cell.expectedCount == 0 -> append(", no habits scheduled")
                                    cell.offDayCompletedHabits.isNotEmpty() ->
                                        append(", ${cell.completedCount} of ${cell.expectedCount} completed, ${cell.offDayCompletedHabits.size} off-day completed")
                                    else -> append(", ${cell.completedCount} of ${cell.expectedCount} completed")
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(fillColor)
                                    .then(
                                        when {
                                            isSelected -> Modifier.border(
                                                2.dp,
                                                MaterialTheme.colorScheme.onBackground,
                                                RoundedCornerShape(8.dp)
                                            )
                                            isToday -> Modifier.border(
                                                1.5.dp,
                                                primary,
                                                RoundedCornerShape(8.dp)
                                            )
                                            else -> Modifier
                                        }
                                    )
                                    .clickable { onSelectDate(cell.date) }
                                    .semantics { contentDescription = a11yText },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cell.date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = textColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.analytics_heatmap_less),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                (0..4).forEach { level ->
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                heatmapCellColor(
                                    intensityLevel = level,
                                    primary = primary,
                                    emptyColor = baseEmpty,
                                    dim = false,
                                    outsideAlpha = 1f
                                )
                            )
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                }
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = stringResource(R.string.analytics_heatmap_more),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Selected date details panel
            selectedCell?.let { cell ->
                Spacer(modifier = Modifier.height(12.dp))
                AnimatedContent(
                    targetState = cell,
                    transitionSpec = {
                        fadeIn(MotionSpec.standardTween(MotionSpec.FAST_MS)) togetherWith
                            fadeOut(MotionSpec.standardTween(MotionSpec.FAST_MS))
                    },
                    label = "selectedHeatmapDay"
                ) { activeCell ->
                    SelectedCalendarDayDetails(cell = activeCell)
                }
            }
        }
    }
}

@Composable
private fun SelectedCalendarDayDetails(cell: CalendarDayCell) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cell.date.format(FullShortDateFormatter),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!cell.isFuture && !cell.isBeforeAllStarts && cell.expectedCount > 0) {
                    Text(
                        text = "${cell.completedCount}/${cell.expectedCount} (${cell.completionPercent}%)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            when {
                cell.isFuture -> Text(
                    text = stringResource(R.string.analytics_heatmap_future_day),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                cell.isBeforeAllStarts -> Text(
                    text = stringResource(R.string.analytics_heatmap_before_start),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                cell.completedHabits.isEmpty() &&
                    cell.missedHabits.isEmpty() &&
                    cell.offDayCompletedHabits.isEmpty() -> Text(
                    text = stringResource(R.string.analytics_heatmap_none_scheduled),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> {
                    if (cell.completedHabits.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.analytics_heatmap_completed_list,
                                cell.completedHabits.joinToString(", ") { it.name }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (cell.offDayCompletedHabits.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.analytics_heatmap_off_day_list,
                                cell.offDayCompletedHabits.joinToString(", ") { it.name }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (cell.missedHabits.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.analytics_heatmap_missed_list,
                                cell.missedHabits.joinToString(", ") { it.name }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (cell.unscheduledHabits.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.analytics_heatmap_optional_list,
                                cell.unscheduledHabits.joinToString(", ") { it.name }
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun heatmapCellColor(
    intensityLevel: Int,
    primary: Color,
    emptyColor: Color,
    dim: Boolean,
    outsideAlpha: Float
): Color {
    val base = when (intensityLevel) {
        1 -> primary.copy(alpha = 0.25f)
        2 -> primary.copy(alpha = 0.48f)
        3 -> primary.copy(alpha = 0.72f)
        4 -> primary
        else -> emptyColor
    }
    return if (dim) base.copy(alpha = base.alpha * outsideAlpha) else base
}
