package com.habitvault.app.presentation.review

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.model.ImprovementRecommendation
import com.habitvault.app.domain.model.WeeklyReviewReport
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.AnimatedProgressRing
import com.habitvault.app.presentation.common.AnimatedSection
import com.habitvault.app.presentation.common.ModernEmptyState
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WeekLabelFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyReviewScreen(
    uiState: WeeklyReviewUiState,
    onBack: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onToggleDemoPreview: (Boolean) -> Unit,
    onDismissRecommendation: (String) -> Unit,
    onResetDismissed: () -> Unit,
    onRequestApplyRecommendation: (ImprovementRecommendation) -> Unit,
    onConfirmApplyTarget: () -> Unit,
    onDismissApplyDialog: () -> Unit,
    onExplainWithAi: () -> Unit,
    onGenerateAiPlan: () -> Unit,
    onDismissAiOutputs: () -> Unit,
    onOpenAiSetup: () -> Unit,
    onFeedbackShown: () -> Unit,
    onErrorShown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onFeedbackShown()
    }
    LaunchedEffect(uiState.errorMessage) {
        val err = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
        onErrorShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Smart Weekly Review", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        val report = uiState.report
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.isLoading || report == null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.size(10.dp))
                        Text("Calculating weekly review…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                return@LazyColumn
            }

            item(key = "week_nav") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onPreviousWeek) {
                            Icon(painter = painterResource(R.drawable.ic_chevron_left), contentDescription = "Previous week")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${report.weekStart.format(WeekLabelFormatter)} – ${report.weekEnd.format(WeekLabelFormatter)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (report.isCurrentWeek) "Current week (upcoming days excluded)" else "Completed week",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = onNextWeek, enabled = uiState.canGoNextWeek) {
                            Icon(painter = painterResource(R.drawable.ic_chevron_right), contentDescription = "Next week")
                        }
                    }
                }
            }

            if (uiState.hasDemoHabitsInDb) {
                item(key = "demo_toggle") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include Demo Mode data", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "Off by default so genuine weekly stats remain uncontaminated.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = uiState.showDemoPreview, onCheckedChange = onToggleDemoPreview)
                        }
                    }
                }
            }

            item(key = "hero") {
                AnimatedSection(index = 0) {
                    WeeklyHeroCard(report = report)
                }
            }

            if (report.activeHabitCount == 0) {
                item(key = "empty") {
                    ModernEmptyState(
                        iconRes = R.drawable.ic_nav_analytics,
                        title = "No active genuine habits",
                        body = if (uiState.hasDemoHabitsInDb && !uiState.showDemoPreview) {
                            "Demo records are excluded by default. Toggle 'Include Demo Mode data' above to preview this review with sample data."
                        } else {
                            "Add habits and log completions to unlock weekly comparisons and data-based recommendations."
                        }
                    )
                }
                return@LazyColumn
            }

            if (!report.hasSufficientData) {
                item(key = "insufficient_data") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "Insufficient data for high-confidence trends (${report.totalExpected} scheduled opportunities so far).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            item(key = "measurable_summary") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GoalMetricCard(
                        title = "Numeric goals",
                        percent = report.numericGoals.averageAttainmentPercent,
                        deltaPp = report.numericGoals.deltaPercentagePoints,
                        subtitle = "${report.numericGoals.habitCount} habit(s)",
                        modifier = Modifier.weight(1f)
                    )
                    GoalMetricCard(
                        title = "Duration goals",
                        percent = report.durationGoals.averageAttainmentPercent,
                        deltaPp = report.durationGoals.deltaPercentagePoints,
                        subtitle = "${report.durationGoals.habitCount} habit(s)",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (report.insights.isNotEmpty()) {
                item(key = "insights_header") {
                    Text(
                        text = "DATA-BASED INSIGHTS (OFFLINE)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(report.insights, key = { "ins_${it.id}" }) { insight ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(insight.title, style = MaterialTheme.typography.titleSmall)
                                Text(insight.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            insight.metricLabel?.let { badge ->
                                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (report.recommendations.isNotEmpty() || uiState.dismissedCount > 0) {
                item(key = "recs_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECOMMENDED IMPROVEMENTS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (uiState.dismissedCount > 0) {
                            TextButton(onClick = onResetDismissed) {
                                Text("Restore (${uiState.dismissedCount})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                items(report.recommendations, key = { "rec_${it.id}" }) { rec ->
                    RecommendationCard(
                        rec = rec,
                        onDismiss = { onDismissRecommendation(rec.id) },
                        onApply = if (rec.suggestedTargetValueScaled != null) {
                            { onRequestApplyRecommendation(rec) }
                        } else null
                    )
                }
            }

            if (report.routineSummaries.isNotEmpty()) {
                item(key = "routines_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Routine Performance", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            report.routineSummaries.forEach { r ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(r.routineName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val delta = r.deltaPercentagePoints?.let { pp -> " (${formatPp(pp)})" }.orEmpty()
                                        Text(
                                            text = "${r.completedCount}/${r.expectedCount} • ${r.completionPercent ?: 0}%$delta",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    AnimatedHabitProgressBar(
                                        progressFraction = ((r.completionPercent ?: 0) / 100f).coerceIn(0f, 1f),
                                        color = MaterialTheme.colorScheme.primary,
                                        height = 6.dp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "ai_section") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Optional Cloud AI Coaching", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = "Local statistics remain the source of truth. Cloud AI only interprets verified stats and never alters saved habits automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.isCloudBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Generating…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (uiState.aiConfiguration.isReady) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onExplainWithAi, enabled = !uiState.isCloudBusy, modifier = Modifier.weight(1f)) {
                                    Text("Explain week")
                                }
                                OutlinedButton(onClick = onGenerateAiPlan, enabled = !uiState.isCloudBusy, modifier = Modifier.weight(1f)) {
                                    Text("Next-week plan")
                                }
                            }
                        } else {
                            OutlinedButton(onClick = onOpenAiSetup, modifier = Modifier.fillMaxWidth()) {
                                Text("Configure Cloud AI (Optional)")
                            }
                        }

                        uiState.aiExplanation?.let { exp ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("AI INTERPRETATION (${exp.modelUsed})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.tertiary)
                            Text(exp.trendExplanation, style = MaterialTheme.typography.bodyMedium)
                            exp.patterns.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                            exp.priorities.forEach { Text("→ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        }

                        uiState.aiImprovementPlan?.let { plan ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("AI IMPROVEMENT PLAN (${plan.modelUsed})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.tertiary)
                            if (plan.overview.isNotBlank()) Text(plan.overview, style = MaterialTheme.typography.bodyMedium)
                            plan.items.forEach { item ->
                                Column(modifier = Modifier.padding(top = 4.dp)) {
                                    Text(item.title, style = MaterialTheme.typography.labelLarge)
                                    if (item.dailyAction.isNotBlank()) Text("Action: ${item.dailyAction}", style = MaterialTheme.typography.bodySmall)
                                    if (item.suggestedAdjustment.isNotBlank()) Text("Adjustment: ${item.suggestedAdjustment}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (plan.workloadNote.isNotBlank()) {
                                Text(plan.workloadNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (uiState.aiExplanation != null || uiState.aiImprovementPlan != null) {
                            TextButton(onClick = onDismissAiOutputs) { Text("Dismiss AI output") }
                        }
                    }
                }
            }
        }
    }

    uiState.pendingApplyRecommendation?.let { rec ->
        AlertDialog(
            onDismissRequest = onDismissApplyDialog,
            title = { Text("Apply target adjustment?") },
            text = { Text("${rec.title}\n\n${rec.suggestedAction}\n\n${rec.estimatedBenefit}") },
            confirmButton = {
                TextButton(onClick = onConfirmApplyTarget) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = onDismissApplyDialog) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WeeklyHeroCard(report: WeeklyReviewReport) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AnimatedProgressRing(
                    progressFraction = ((report.completionPercent ?: 0) / 100f).coerceIn(0f, 1f),
                    percent = report.completionPercent,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    size = 86.dp,
                    strokeWidth = 9.dp,
                    subtitle = if (report.totalExpected > 0) "${report.totalCompleted}/${report.totalExpected}" else null
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (report.includesDemoData) "Weekly Consistency (Demo included)" else "Weekly Consistency",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    val deltaPp = report.delta.completionPercentagePointDelta
                    Text(
                        text = if (deltaPp != null) {
                            "${formatPp(deltaPp)} vs previous week (${report.delta.previousCompletionPercent}%)"
                        } else {
                            "No previous-week baseline yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${report.totalCompleted} done • ${report.totalMissed} missed • ${report.longestActiveStreakValue} best streak",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalMetricCard(
    title: String,
    percent: Int?,
    deltaPp: Int?,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = percent?.let { "$it%" } ?: "—",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = deltaPp?.let { "${formatPp(it)} vs last wk" } ?: subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun RecommendationCard(
    rec: ImprovementRecommendation,
    onDismiss: () -> Unit,
    onApply: (() -> Unit)?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(rec.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                Text(rec.confidence.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            Text(rec.explanation, style = MaterialTheme.typography.bodySmall)
            Text(rec.supportingStats, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text("Suggested: ${rec.suggestedAction}", style = MaterialTheme.typography.bodySmall)
            Text(rec.estimatedBenefit, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDismiss) { Text("Dismiss") }
                if (onApply != null) {
                    Button(onClick = onApply) { Text("Apply target") }
                }
            }
        }
    }
}

private fun formatPp(delta: Int): String = if (delta > 0) "+$delta pp" else "$delta pp"
