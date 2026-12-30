package com.habitvault.app.presentation.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitvault.app.data.settings.ThemeMode
import com.habitvault.app.presentation.theme.GlassBorderDark
import com.habitvault.app.presentation.theme.GlassBorderLight
import com.habitvault.app.presentation.theme.HvCoral
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvRadius

@Composable
fun bentoGlassBorder(): BorderStroke {
    val mode = LocalAppearancePreferences.current.themeMode
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    return BorderStroke(1.dp, if (dark) GlassBorderDark else GlassBorderLight)
}

@Composable
fun BentoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = HvRadius.Card,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    border: BorderStroke = bentoGlassBorder(),
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Surface(
        modifier = modifier
            .clip(shape)
            .then(clickMod),
        shape = shape,
        color = containerColor,
        border = border
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun GradientHeroCard(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = HvRadius.Hero,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors = colors))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .then(clickMod)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

data class DonutSlice(
    val label: String,
    val value: Long,
    val valueFormatted: String,
    val color: Color
)

@Composable
fun FinanceDonutChart(
    slices: List<DonutSlice>,
    centerLabel: String,
    centerValue: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 148.dp,
    strokeWidth: Dp = 20.dp
) {
    val motion = LocalMotionConfig.current
    val total = slices.sumOf { it.value.coerceAtLeast(0L) }.toFloat()
    val progress by animateFloatAsState(
        targetValue = if (total > 0f) 1f else 0f,
        animationSpec = motion.progressTween(),
        label = "donutSweep"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(ringSize)) {
                val strokePx = strokeWidth.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val topLeft = Offset(inset, inset)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                )
                if (total > 0f) {
                    var start = -90f
                    slices.forEach { slice ->
                        val sweep = (slice.value.coerceAtLeast(0L) / total) * 360f * progress
                        if (sweep > 0.5f) {
                            drawArc(
                                color = slice.color,
                                startAngle = start,
                                sweepAngle = (sweep - 2f).coerceAtLeast(0.5f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                            )
                        }
                        start += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = centerValue,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            slices.take(6).forEach { slice ->
                val pct = if (total > 0f) ((slice.value / total) * 100f).toInt() else 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(slice.color)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$pct%  •  ${slice.valueFormatted}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

data class IncomeExpenseMonthPoint(
    val label: String,
    val incomeMinor: Long,
    val expenseMinor: Long
)

@Composable
fun IncomeExpenseBarChart(
    points: List<IncomeExpenseMonthPoint>,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 132.dp
) {
    val motion = LocalMotionConfig.current
    val maxVal = points.maxOfOrNull { maxOf(it.incomeMinor, it.expenseMinor) }?.coerceAtLeast(1L) ?: 1L
    val scale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = motion.progressTween(),
        label = "incomeExpenseScale"
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEach { pt ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                    ) {
                        val barW = (size.width * 0.36f).coerceAtLeast(4.dp.toPx())
                        val gap = 3.dp.toPx()
                        val cx = size.width / 2f
                        val incH = ((pt.incomeMinor.toFloat() / maxVal) * size.height * scale)
                            .coerceAtLeast(if (pt.incomeMinor > 0L) 6.dp.toPx() else 0f)
                        val expH = ((pt.expenseMinor.toFloat() / maxVal) * size.height * scale)
                            .coerceAtLeast(if (pt.expenseMinor > 0L) 6.dp.toPx() else 0f)
                        val r = CornerRadius(barW / 2f, barW / 2f)
                        drawRoundRect(
                            color = HvEmerald,
                            topLeft = Offset(cx - barW - gap / 2f, size.height - incH),
                            size = Size(barW, incH),
                            cornerRadius = r
                        )
                        drawRoundRect(
                            color = HvCoral,
                            topLeft = Offset(cx + gap / 2f, size.height - expH),
                            size = Size(barW, expH),
                            cornerRadius = r
                        )
                    }
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(HvEmerald))
                Text("Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(HvCoral))
                Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
