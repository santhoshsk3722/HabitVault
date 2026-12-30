package com.habitvault.app.presentation.habits

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.presentation.common.AnimatedSection
import com.habitvault.app.presentation.common.CompletionToggleButton
import com.habitvault.app.presentation.common.DeleteHabitConfirmDialog
import com.habitvault.app.presentation.common.HabitIconBadge
import com.habitvault.app.presentation.common.HabitStreakBadge
import com.habitvault.app.presentation.common.LocalMotionConfig
import com.habitvault.app.presentation.common.MeasurableProgressInline
import com.habitvault.app.presentation.common.ModernEmptyState
import com.habitvault.app.presentation.common.MotionSpec
import com.habitvault.app.presentation.common.ProgressEntryDialog
import com.habitvault.app.presentation.common.StreakStatChip
import com.habitvault.app.presentation.common.WeeklyHistoryStrip
import com.habitvault.app.presentation.common.toAccentColor
import com.habitvault.app.presentation.common.toDisplayTime
import com.habitvault.app.presentation.common.toShortDisplayDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(
    uiState: HabitsUiState,
    onAddHabit: () -> Unit,
    onEditHabit: (Long) -> Unit,
    onToggleHabit: (Long) -> Unit,
    onRequestDelete: (Habit) -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onRequestArchive: (Habit) -> Unit = {},
    onConfirmArchive: () -> Unit = {},
    onDismissArchive: () -> Unit = {},
    onUnarchiveHabit: (Long) -> Unit = {},
    onToggleShowArchived: () -> Unit = {},
    onSelectDate: (LocalDate) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onJumpToToday: () -> Unit,
    onManageCategories: () -> Unit,
    onOpenProgressDialog: (Long) -> Unit = {},
    onDismissProgressDialog: () -> Unit = {},
    onAddProgressEntry: (Long, Long, String) -> Unit = { _, _, _ -> },
    onUpdateProgressEntry: (Long, Long, String) -> Unit = { _, _, _ -> },
    onDeleteProgressEntry: (Long) -> Unit = {},
    routinesContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) } // 0 = Today, 1 = Routines, 2 = Calendar

    if (activeTab == 1 && routinesContent != null) {
        Column(modifier = modifier.fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                SegmentedButton(
                    selected = false,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
                ) { Text("Today") }
                SegmentedButton(
                    selected = true,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
                ) { Text("Routines") }
                SegmentedButton(
                    selected = false,
                    onClick = { activeTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
                ) { Text("Calendar") }
            }
            routinesContent()
        }
        return
    }

    if (activeTab == 2) {
        HabitsCalendarTabView(
            uiState = uiState,
            onSelectTab = { activeTab = it },
            onSelectDate = onSelectDate,
            modifier = modifier
        )
        return
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = stringResource(R.string.nav_habits),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (!uiState.isSelectedDateToday) {
                        TextButton(onClick = onJumpToToday) {
                            Text(text = stringResource(R.string.action_today))
                        }
                    }
                    IconButton(onClick = onManageCategories) {
                        Icon(
                            painter = painterResource(R.drawable.ic_label),
                            contentDescription = stringResource(R.string.categories_title)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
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
                top = 8.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (routinesContent != null) {
                item(key = "habits_routines_toggle") {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = activeTab == 0,
                            onClick = { activeTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
                        ) { Text("Today") }
                        SegmentedButton(
                            selected = activeTab == 1,
                            onClick = { activeTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
                        ) { Text("Routines") }
                        SegmentedButton(
                            selected = activeTab == 2,
                            onClick = { activeTab = 2 },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
                        ) { Text("Calendar") }
                    }
                }
            }

            item(key = "date_selector") {
                DateSelectorBar(
                    selectedDate = uiState.selectedDate,
                    isToday = uiState.isSelectedDateToday,
                    onPreviousDay = onPreviousDay,
                    onNextDay = onNextDay,
                    onOpenPicker = { showDatePicker = true }
                )
            }

            when {
                uiState.isLoading -> {
                    item(key = "loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 3.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = stringResource(R.string.dashboard_loading))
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

                uiState.habits.isEmpty() -> {
                    item(key = "empty") {
                        AnimatedSection(index = 1) {
                            ModernEmptyState(
                                iconRes = R.drawable.ic_habit_check,
                                title = stringResource(R.string.habits_empty_title),
                                body = stringResource(R.string.habits_empty_body),
                                actionLabel = stringResource(R.string.action_add_habit),
                                onAction = onAddHabit
                            )
                        }
                    }
                }

                else -> {
                    items(
                        items = uiState.habits,
                        key = { it.habit.id }
                    ) { item ->
                        HabitDetailCard(
                            item = item,
                            selectedDate = uiState.selectedDate,
                            onToggle = {
                                if (item.habit.trackingType.isMeasurable) {
                                    onOpenProgressDialog(item.habit.id)
                                } else {
                                    onToggleHabit(item.habit.id)
                                }
                            },
                            onOpenProgress = { onOpenProgressDialog(item.habit.id) },
                            onEdit = { onEditHabit(item.habit.id) },
                            onArchive = { onRequestArchive(item.habit) },
                            onDelete = { onRequestDelete(item.habit) }
                        )
                    }
                }
            }

            if (uiState.archivedHabits.isNotEmpty()) {
                item(key = "archived_toggle") {
                    TextButton(
                        onClick = onToggleShowArchived,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            painter = painterResource(
                                if (uiState.showArchivedSection) R.drawable.ic_arrow_up
                                else R.drawable.ic_arrow_down
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.showArchivedSection) {
                                stringResource(R.string.habits_hide_archived, uiState.archivedHabits.size)
                            } else {
                                stringResource(R.string.habits_show_archived, uiState.archivedHabits.size)
                            }
                        )
                    }
                }

                if (uiState.showArchivedSection) {
                    items(
                        items = uiState.archivedHabits,
                        key = { "archived_${it.id}" }
                    ) { archived ->
                        ArchivedHabitCard(
                            habit = archived,
                            onUnarchive = { onUnarchiveHabit(archived.id) },
                            onDelete = { onRequestDelete(archived) }
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = uiState.selectedDate
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val pickedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onSelectDate(pickedDate)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(text = stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    uiState.habitPendingArchive?.let { habit ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissArchive,
            title = { Text(text = stringResource(R.string.archive_habit_dialog_title)) },
            text = { Text(text = stringResource(R.string.archive_habit_dialog_body, habit.name)) },
            confirmButton = {
                TextButton(onClick = onConfirmArchive) {
                    Text(text = stringResource(R.string.action_archive))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissArchive) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    uiState.habitPendingDelete?.let { habit ->
        DeleteHabitConfirmDialog(
            habitName = habit.name,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete
        )
    }

    val dialogItem = uiState.progressDialogHabitId?.let { id ->
        uiState.habits.firstOrNull { it.habit.id == id }
    }
    if (dialogItem != null) {
        ProgressEntryDialog(
            habit = dialogItem.habit,
            date = uiState.selectedDate,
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
private fun DateSelectorBar(
    selectedDate: LocalDate,
    isToday: Boolean,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onOpenPicker: () -> Unit
) {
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
            IconButton(onClick = onPreviousDay) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = stringResource(R.string.cd_previous_day)
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenPicker)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calendar),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            val motion = LocalMotionConfig.current
            AnimatedContent(
                targetState = if (isToday) {
                    "Today, ${selectedDate.toShortDisplayDate()}"
                } else {
                    selectedDate.toShortDisplayDate()
                },
                transitionSpec = {
                    if (!motion.effectiveAnimationsEnabled) {
                        fadeIn(motion.standardTween(0)) togetherWith fadeOut(motion.standardTween(0))
                    } else {
                        (fadeIn(motion.standardTween(MotionSpec.FAST_MS)) +
                            slideInVertically { it / 3 }) togetherWith
                            (fadeOut(motion.standardTween(MotionSpec.FAST_MS)) +
                                slideOutVertically { -it / 3 })
                    }
                },
                label = "habitsSelectedDateLabel"
            ) { dateLabel ->
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            IconButton(onClick = onNextDay) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.cd_next_day)
                )
            }
        }
    }
}

@Composable
private fun HabitDetailCard(
    item: HabitWithProgress,
    selectedDate: LocalDate,
    onToggle: () -> Unit,
    onOpenProgress: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val habit = item.habit
    val accent = habit.color.toAccentColor()
    val motion = LocalMotionConfig.current
    val unitSuffix = if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) "wk" else "d"
    var expanded by remember(habit.id) { mutableStateOf(true) }
    val metadataParts = buildList {
        add(habit.categoryName)
        add(habit.frequency.displayLabel())
        habit.reminderTime?.let { add(it.toDisplayTime()) }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(motion.snappySpring())
            .clip(RoundedCornerShape(20.dp))
            .clickable { expanded = !expanded },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.isCompletedOnSelectedDate) {
                accent.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HabitIconBadge(icon = habit.icon, color = habit.color, size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = metadataParts.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.currentStreak > 0 && !expanded) {
                            HabitStreakBadge(
                                text = "${item.currentStreak}$unitSuffix",
                                accentColor = accent
                            )
                        }
                    }
                }
                Icon(
                    painter = painterResource(
                        if (expanded) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down
                    ),
                    contentDescription = if (expanded) "Collapse details" else "Expand details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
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
                Spacer(modifier = Modifier.height(10.dp))
                MeasurableProgressInline(
                    habit = habit,
                    summary = summary,
                    onOpenEntries = onOpenProgress
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(MotionSpec.standardTween(MotionSpec.FAST_MS)) +
                    expandVertically(MotionSpec.softSpring()),
                exit = fadeOut(MotionSpec.standardTween(MotionSpec.FAST_MS)) +
                    shrinkVertically(MotionSpec.softSpring())
            ) {
                Column {
                    if (habit.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = habit.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (selectedDate.isBefore(habit.startDate)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.habit_starts_on,
                                habit.startDate.toShortDisplayDate()
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (!item.isScheduledOnSelectedDate) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.habit_not_scheduled_date),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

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
                        if (habit.frequency.type == HabitFrequencyType.CUSTOM_WEEKLY) {
                            StreakStatChip(
                                label = stringResource(R.string.label_this_week),
                                valueText = "${item.completedThisWeek}/${habit.frequency.weeklyTargetCount}",
                                accentColor = accent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    WeeklyHistoryStrip(
                        history = item.weeklyHistory,
                        accentColor = accent
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onArchive) {
                            Icon(
                                painter = painterResource(R.drawable.ic_archive),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.action_archive))
                        }
                        TextButton(onClick = onEdit) {
                            Icon(
                                painter = painterResource(R.drawable.ic_edit),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.action_edit))
                        }
                        TextButton(onClick = onDelete) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedHabitCard(
    habit: Habit,
    onUnarchive: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HabitIconBadge(icon = habit.icon, color = habit.color, size = 38.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = habit.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${habit.categoryName} • ${stringResource(R.string.label_archived)}",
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
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun HabitsCalendarTabView(
    uiState: HabitsUiState,
    onSelectTab: (Int) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val month = java.time.YearMonth.from(uiState.selectedDate)
    val daysInMonth = month.lengthOfMonth()
    val firstDayOffset = (month.atDay(1).dayOfWeek.value - 1).coerceIn(0, 6)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = false,
                onClick = { onSelectTab(0) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3)
            ) { Text("Today") }
            SegmentedButton(
                selected = false,
                onClick = { onSelectTab(1) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3)
            ) { Text("Routines") }
            SegmentedButton(
                selected = true,
                onClick = { onSelectTab(2) },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3)
            ) { Text("Calendar") }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.getDefault())),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val totalCells = firstDayOffset + daysInMonth
                val rows = (totalCells + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - firstDayOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val date = month.atDay(dayNum)
                                    val isSelected = date == uiState.selectedDate
                                    val completedCount = uiState.habits.count { item ->
                                        item.weeklyHistory.any {
                                            it.date == date && it.status == com.habitvault.app.domain.model.DayCompletionStatus.COMPLETED
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp),
                                        onClick = { onSelectDate(date) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            completedCount > 0 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        val completedOnSelected = uiState.habits.count { it.isCompletedOnSelectedDate }
        Text(
            text = "${uiState.selectedDate}: $completedOnSelected / ${uiState.habits.size} habits completed",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
