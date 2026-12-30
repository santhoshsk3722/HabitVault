package com.habitvault.app.presentation.dashboard

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.finance.FinanceOverview
import com.habitvault.app.domain.finance.MoneyFormatter
import com.habitvault.app.domain.model.DailyProgressSummary
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.presentation.common.AnimatedSection
import com.habitvault.app.presentation.common.BentoCard
import com.habitvault.app.presentation.common.CompletionToggleButton
import com.habitvault.app.presentation.common.GradientHeroCard
import com.habitvault.app.presentation.common.HabitIconBadge
import com.habitvault.app.presentation.common.HabitStreakBadge
import com.habitvault.app.presentation.common.MeasurableProgressInline
import com.habitvault.app.presentation.common.ModernEmptyState
import com.habitvault.app.presentation.common.MotionSpec
import com.habitvault.app.presentation.common.ProgressEntryDialog
import com.habitvault.app.presentation.common.bentoGlassBorder
import com.habitvault.app.presentation.common.toAccentColor
import com.habitvault.app.presentation.common.toDisplayTime
import com.habitvault.app.presentation.common.toFullDisplayDate
import com.habitvault.app.presentation.theme.HabitVaultTheme
import com.habitvault.app.presentation.theme.HvAmber
import com.habitvault.app.presentation.theme.HvCoral
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvIndigo
import com.habitvault.app.presentation.theme.HvPurple
import com.habitvault.app.presentation.theme.HvTeal
import java.time.LocalDate
import java.time.LocalTime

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
    onOpenAiAssistant: () -> Unit = {},
    onOpenWeeklyReview: () -> Unit = {},
    financeOverview: FinanceOverview? = null,
    onOpenMoney: () -> Unit = {},
    onQuickAddExpense: () -> Unit = {},
    onQuickAddIncome: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showFocusTimerSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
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
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 14.dp,
                bottom = 104.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                ModernDashboardHeader(
                    today = uiState.today,
                    onOpenNotifications = onOpenNotifications,
                    onOpenProfile = onOpenProfile
                )
            }

            item(key = "progress_hero") {
                AnimatedSection(index = 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Left Bento Hero: Daily Habit Completion Ring (Indigo -> Purple)
                        GradientHeroCard(
                            colors = listOf(HvIndigo, HvPurple),
                            modifier = Modifier.weight(1f),
                            contentPadding = 14.dp
                        ) {
                            Text(
                                text = "DAILY HABITS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                                    val fraction = (uiState.summary.completionPercent / 100f).coerceIn(0f, 1f)
                                    Canvas(modifier = Modifier.size(54.dp)) {
                                        val sw = 6.dp.toPx()
                                        drawArc(
                                            color = Color.White.copy(alpha = 0.24f),
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = Stroke(width = sw, cap = StrokeCap.Round)
                                        )
                                        drawArc(
                                            color = Color.White,
                                            startAngle = -90f,
                                            sweepAngle = 360f * fraction,
                                            useCenter = false,
                                            style = Stroke(width = sw, cap = StrokeCap.Round)
                                        )
                                    }
                                    Text(
                                        text = "${uiState.summary.completionPercent}%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = Color.White
                                    )
                                }
                                Column {
                                    val remaining = (uiState.summary.scheduledTodayCount - uiState.summary.completedTodayCount).coerceAtLeast(0)
                                    val bestStreak = uiState.todayHabits.maxOfOrNull { it.currentStreak } ?: 0
                                    Text(
                                        text = "${uiState.summary.completedTodayCount}/${uiState.summary.scheduledTodayCount}",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (bestStreak > 0) "$remaining left • ${bestStreak}d streak" else "$remaining left • ${uiState.summary.totalActiveHabits} active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Right Bento Hero: Total Savings (Emerald -> Teal)
                        GradientHeroCard(
                            colors = listOf(Color(0xFF059669), HvTeal),
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMoney,
                            contentPadding = 14.dp
                        ) {
                            Text(
                                text = "TOTAL SAVINGS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = MoneyFormatter.formatCompact(
                                    financeOverview?.totalConfirmedSavingsMinor ?: 0L
                                ),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val rewardMinor = financeOverview?.totalHabitRewardSavingsMinor ?: 0L
                            val pendingCount = financeOverview?.pendingHabitRewardCount ?: 0
                            Text(
                                text = when {
                                    pendingCount > 0 -> "$pendingCount reward(s) pending"
                                    rewardMinor > 0L -> "${MoneyFormatter.formatCompact(rewardMinor)} from habits"
                                    else -> "Tap to open vault"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "cashflow_row") {
                val monthSummary = financeOverview?.monthSummary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BentoCard(
                        modifier = Modifier.weight(1f),
                        onClick = onOpenMoney,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(HvEmerald))
                            Text(
                                text = "Income",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = MoneyFormatter.format(monthSummary?.incomeMinor ?: 0L),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                    BentoCard(
                        modifier = Modifier.weight(1f),
                        onClick = onOpenMoney,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(HvCoral))
                            Text(
                                text = "Expenses",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = MoneyFormatter.format(monthSummary?.netExpenseMinor ?: 0L),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            financeOverview?.monthSummary?.overallBudgetStatus?.let { budgetStatus ->
                item(key = "budget_bar") {
                    val barColor = when {
                        budgetStatus.isExceeded -> HvCoral
                        budgetStatus.isAlertTriggered -> HvAmber
                        else -> HvTeal
                    }
                    BentoCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenMoney,
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Monthly Budget",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${budgetStatus.percentUsed}% • ${MoneyFormatter.formatCompact(budgetStatus.spentMinor)} / ${MoneyFormatter.formatCompact(budgetStatus.budget.limitMinor)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = barColor
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { (budgetStatus.percentUsed / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = barColor,
                            trackColor = barColor.copy(alpha = 0.16f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            item(key = "ai_shortcut") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionPill("+ Expense", HvCoral, onQuickAddExpense)
                    QuickActionPill("+ Income", HvEmerald, onQuickAddIncome)
                    QuickActionPill("+ Habit", HvTeal, onAddHabit)
                    QuickActionPill("Focus Timer", HvIndigo, { showFocusTimerSheet = true })
                    QuickActionPill("Transactions", HvAmber, onOpenMoney)
                    QuickActionPill("Weekly Review", HvIndigo, onOpenWeeklyReview)
                    QuickActionPill("AI Coach", HvPurple, onOpenAiAssistant)
                }
            }

            when {
                uiState.isLoading -> {
                    item(key = "loading") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            com.habitvault.app.presentation.common.SkeletonLoadingCard(lines = 3)
                            Text(
                                text = stringResource(R.string.dashboard_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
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
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Text(
                                    text = stringResource(R.string.dashboard_error_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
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
                        AnimatedSection(index = 1) {
                            ModernEmptyState(
                                iconRes = if (uiState.otherActiveHabitsCount > 0) {
                                    R.drawable.ic_calendar
                                } else {
                                    R.drawable.ic_habit_star
                                },
                                title = if (uiState.otherActiveHabitsCount > 0) {
                                    stringResource(R.string.dashboard_no_habits_today_title)
                                } else {
                                    stringResource(R.string.dashboard_empty_title)
                                },
                                body = if (uiState.otherActiveHabitsCount > 0) {
                                    stringResource(R.string.dashboard_no_habits_today_body)
                                } else {
                                    stringResource(R.string.dashboard_empty_body)
                                },
                                actionLabel = stringResource(R.string.action_add_habit),
                                onAction = onAddHabit
                            )
                        }
                    }
                }

                else -> {
                    item(key = "today_section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.dashboard_today_section_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = "${uiState.summary.completedTodayCount} / ${uiState.summary.scheduledTodayCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = uiState.todayHabits,
                        key = { _, item -> item.habit.id }
                    ) { index, item ->
                        AnimatedSection(index = index + 1) {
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
                    }

                    if (uiState.otherActiveHabitsCount > 0) {
                        item(key = "other_active_hint") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.dashboard_other_active_hint,
                                        uiState.otherActiveHabitsCount
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            val completedHabits = uiState.todayHabits.filter { it.isCompletedOnSelectedDate }.take(2)
            val topSpend = financeOverview?.monthSummary?.spendByCategory?.take(2).orEmpty()
            if (completedHabits.isNotEmpty() || topSpend.isNotEmpty()) {
                item(key = "recent_activity") {
                    BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        Text(
                            text = "Recent Activity",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        completedHabits.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Habit • ${item.habit.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HvEmerald
                                )
                            }
                        }
                        topSpend.forEach { slice ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Money • ${slice.categoryName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = MoneyFormatter.formatCompact(slice.netSpendMinor),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = HvCoral
                                )
                            }
                        }
                    }
                }
            }
            item(key = "daily_reflection") {
                val context = LocalContext.current
                val reflectionStore = remember(context) {
                    com.habitvault.app.data.settings.DailyReflectionStore(context)
                }
                val savedReflection = remember(uiState.today) { reflectionStore.load(uiState.today) }
                var selectedMood by remember(uiState.today) { mutableStateOf(savedReflection.mood) }
                var reflectionNote by remember(uiState.today) { mutableStateOf(savedReflection.note) }
                var savedAck by remember(uiState.today) { mutableStateOf(false) }

                BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                    Text(
                        text = "Daily Check-In",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.habitvault.app.data.settings.DailyMood.entries.forEach { mood ->
                            androidx.compose.material3.FilterChip(
                                selected = selectedMood == mood,
                                onClick = {
                                    selectedMood = mood
                                    reflectionStore.save(uiState.today, mood, reflectionNote)
                                    savedAck = true
                                },
                                label = { Text(mood.label, maxLines = 1) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    androidx.compose.material3.OutlinedTextField(
                        value = reflectionNote,
                        onValueChange = {
                            reflectionNote = it
                            savedAck = false
                        },
                        label = { Text("Quick reflection (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (savedAck) "Saved locally" else "Stored offline for ${uiState.today}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (savedAck) HvEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        androidx.compose.material3.TextButton(
                            onClick = {
                                reflectionStore.save(uiState.today, selectedMood, reflectionNote)
                                savedAck = true
                            }
                        ) {
                            Text("Save Check-In")
                        }
                    }
                }
            }
        }
    }

    if (showFocusTimerSheet) {
        com.habitvault.app.presentation.common.FocusTimerBottomSheet(
            durationHabits = uiState.todayHabits.map { it.habit },
            onLogMinutesToHabit = { habitId, mins ->
                onAddProgressEntry(habitId, mins * 60L, "Focus Timer")
            },
            onDismiss = { showFocusTimerSheet = false }
        )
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
private fun QuickActionPill(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = bentoGlassBorder()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(accent))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ModernDashboardHeader(
    today: LocalDate,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val greeting = remember {
        val hour = LocalTime.now().hour
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = today.toFullDisplayDate(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.IconButton(onClick = onOpenNotifications) {
                Icon(
                    painter = painterResource(R.drawable.ic_notifications),
                    contentDescription = "Notifications and pending updates",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.material3.IconButton(onClick = onOpenProfile) {
                Icon(
                    painter = painterResource(R.drawable.ic_nav_settings),
                    contentDescription = "Open Profile",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
    val completed = item.isCompletedOnSelectedDate
    val cardBg by animateColorAsState(
        targetValue = if (completed) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = MotionSpec.standardTween(),
        label = "habitCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (completed) {
            accent.copy(alpha = 0.4f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
        animationSpec = MotionSpec.standardTween(),
        label = "habitCardBorder"
    )

    val subtitleParts = buildList {
        add(habit.categoryName)
        if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) {
            add("${item.completedThisWeek}/${habit.frequency.weeklyTargetCount} wk")
        }
        habit.reminderTime?.let { add(it.toDisplayTime()) }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HabitIconBadge(icon = habit.icon, color = habit.color, size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (completed) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (completed) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = subtitleParts.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.currentStreak > 0) {
                            val unit = if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) "w" else "d"
                            HabitStreakBadge(
                                text = "${item.currentStreak}$unit",
                                accentColor = accent
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                CompletionToggleButton(
                    completed = completed,
                    color = habit.color,
                    contentDescription = if (completed) {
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
                    date = LocalDate.of(2026, 12, 30),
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
