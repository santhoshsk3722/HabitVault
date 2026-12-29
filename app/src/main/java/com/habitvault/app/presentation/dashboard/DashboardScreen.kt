package com.habitvault.app.presentation.dashboard

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.AnimatedPercentText
import com.habitvault.app.presentation.common.CompletionToggleButton
import com.habitvault.app.presentation.common.HabitIconBadge
import com.habitvault.app.presentation.common.MeasurableProgressInline
import com.habitvault.app.presentation.common.ProgressEntryDialog
import com.habitvault.app.presentation.common.toAccentColor
import com.habitvault.app.presentation.common.toDisplayTime
import com.habitvault.app.presentation.common.toFullDisplayDate
import com.habitvault.app.presentation.theme.HabitVaultTheme
import java.time.LocalDate

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onAddHabit: () -> Unit,
    onEditHabit: (Long) -> Unit,
    onToggleHabit: (Long) -> Unit,
    onOpenProgressDialog: (Long) -> Unit = {},
    onDismissProgressDialog: () -> Unit = {},
    onAddProgressEntry: (Long, Long, String) -> Unit = { _, _, _ -> },
    onUpdateProgressEntry: (Long, Long, String) -> Unit = { _, _, _ -> },
    onDeleteProgressEntry: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddHabit,
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null
                    )
                },
                text = { Text(text = stringResource(R.string.action_add_habit)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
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
                top = 16.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") {
                CompactDashboardHeader(today = uiState.today)
            }

            item(key = "progress_card") {
                DailyProgressCard(summary = uiState.summary)
            }

            when {
                uiState.isLoading -> {
                    item(key = "loading") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            tonalElevation = 1.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 3.dp
                                )
                                Text(
                                    text = stringResource(R.string.dashboard_loading),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                uiState.errorMessage != null -> {
                    item(key = "error") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = stringResource(R.string.dashboard_error_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = uiState.errorMessage,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                uiState.todayHabits.isEmpty() -> {
                    item(key = "empty") {
                        DashboardEmptyStateCard(
                            hasOtherHabits = uiState.otherActiveHabitsCount > 0,
                            onAddHabit = onAddHabit
                        )
                    }
                }

                else -> {
                    item(key = "today_section_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.dashboard_today_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${uiState.summary.completedTodayCount}/${uiState.summary.scheduledTodayCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    items(
                        items = uiState.todayHabits,
                        key = { it.habit.id }
                    ) { item ->
                        TodayHabitRowCard(
                            item = item,
                            onToggle = {
                                if (item.habit.trackingType.isMeasurable) {
                                    onOpenProgressDialog(item.habit.id)
                                } else {
                                    onToggleHabit(item.habit.id)
                                }
                            },
                            onOpenProgress = { onOpenProgressDialog(item.habit.id) },
                            onEdit = { onEditHabit(item.habit.id) }
                        )
                    }

                    if (uiState.otherActiveHabitsCount > 0) {
                        item(key = "other_active_hint") {
                            Text(
                                text = stringResource(
                                    R.string.dashboard_other_active_hint,
                                    uiState.otherActiveHabitsCount
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    val dialogItem = uiState.progressDialogHabitId?.let { id ->
        uiState.todayHabits.firstOrNull { it.habit.id == id }
    }
    if (dialogItem != null) {
        ProgressEntryDialog(
            habit = dialogItem.habit,
            date = uiState.today,
            summary = dialogItem.measurableProgress,
            entries = dialogItem.entriesOnSelectedDate,
            onAddEntry = { valueScaled, note -> onAddProgressEntry(dialogItem.habit.id, valueScaled, note) },
            onUpdateEntry = onUpdateProgressEntry,
            onDeleteEntry = onDeleteProgressEntry,
            onDismiss = onDismissProgressDialog
        )
    }
}

@Composable
private fun CompactDashboardHeader(today: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = today.toFullDisplayDate(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DailyProgressCard(summary: DailyProgressSummary) {
    val targetFraction = (summary.completionPercent / 100f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetFraction,
        label = "dailyProgress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.dashboard_progress_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.dashboard_progress_fraction,
                            summary.completedTodayCount,
                            summary.scheduledTodayCount
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
                AnimatedPercentText(
                    percent = summary.completionPercent,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedHabitProgressBar(
                progressFraction = animatedProgress,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                height = 10.dp
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProgressMiniMetric(
                    label = stringResource(R.string.dashboard_stat_active_label),
                    value = summary.totalActiveHabits.toString(),
                    modifier = Modifier.weight(1f)
                )
                ProgressMiniMetric(
                    label = stringResource(R.string.dashboard_stat_completed_today_label),
                    value = summary.completedTodayCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ProgressMiniMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TodayHabitRowCard(
    item: HabitWithProgress,
    onToggle: () -> Unit,
    onOpenProgress: () -> Unit,
    onEdit: () -> Unit
) {
    val habit = item.habit
    val accent = habit.color.toAccentColor()
    val subtitleParts = buildList {
        add(habit.categoryName)
        if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) {
            add("${item.completedThisWeek}/${habit.frequency.weeklyTargetCount} this week")
        }
        habit.reminderTime?.let { add(it.toDisplayTime()) }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HabitIconBadge(icon = habit.icon, color = habit.color, size = 42.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (item.isCompletedOnSelectedDate) {
                                TextDecoration.LineThrough
                            } else {
                                TextDecoration.None
                            }
                        ),
                        color = if (item.isCompletedOnSelectedDate) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.currentStreak > 0) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) {
                                stringResource(R.string.streak_weeks_short, item.currentStreak)
                            } else {
                                stringResource(R.string.streak_days_short, item.currentStreak)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = accent
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                CompletionToggleButton(
                    completed = item.isCompletedOnSelectedDate,
                    color = habit.color,
                    contentDescription = if (item.isCompletedOnSelectedDate) {
                        stringResource(R.string.cd_mark_incomplete, habit.name)
                    } else {
                        stringResource(R.string.cd_mark_complete, habit.name)
                    },
                    onClick = onToggle
                )
            }
            item.measurableProgress?.let { summary ->
                Spacer(modifier = Modifier.height(8.dp))
                MeasurableProgressInline(
                    habit = habit,
                    summary = summary,
                    onOpenEntries = onOpenProgress
                )
            }
        }
    }
}

@Composable
private fun DashboardEmptyStateCard(
    hasOtherHabits: Boolean,
    onAddHabit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (hasOtherHabits) {
                    stringResource(R.string.dashboard_no_habits_today_title)
                } else {
                    stringResource(R.string.dashboard_empty_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hasOtherHabits) {
                    stringResource(R.string.dashboard_no_habits_today_body)
                } else {
                    stringResource(R.string.dashboard_empty_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onAddHabit) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = stringResource(R.string.action_add_habit))
            }
        }
    }
}

@Preview(name = "Dashboard Light", showBackground = true)
@Preview(
    name = "Dashboard Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun DashboardScreenPreview() {
    HabitVaultTheme {
        DashboardScreen(
            uiState = DashboardUiState(
                isLoading = false,
                summary = DailyProgressSummary(
                    date = LocalDate.of(2026, 12, 29),
                    totalActiveHabits = 3,
                    scheduledTodayCount = 3,
                    completedTodayCount = 2,
                    completionPercent = 67
                )
            ),
            onAddHabit = {},
            onEditHabit = {},
            onToggleHabit = {}
        )
    }
}
