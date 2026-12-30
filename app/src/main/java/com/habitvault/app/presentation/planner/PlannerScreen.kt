package com.habitvault.app.presentation.planner

import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.logic.DailyPlannerSnapshot
import com.habitvault.app.domain.logic.RoutinePlannerGroup
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitRoutine
import com.habitvault.app.domain.model.HabitWithProgress
import com.habitvault.app.domain.model.RoutineTemplate
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.AnimatedPercentText
import com.habitvault.app.presentation.common.AnimatedProgressRing
import com.habitvault.app.presentation.common.CompletionToggleButton
import com.habitvault.app.presentation.common.HabitIconBadge
import com.habitvault.app.presentation.common.LocalMotionConfig
import com.habitvault.app.presentation.common.MeasurableProgressInline
import com.habitvault.app.presentation.common.ModernEmptyState
import com.habitvault.app.presentation.common.MotionSpec
import com.habitvault.app.presentation.common.ProgressEntryDialog
import com.habitvault.app.presentation.common.toAccentColor
import com.habitvault.app.presentation.common.toDisplayTime
import com.habitvault.app.presentation.common.toDrawableRes
import com.habitvault.app.presentation.common.toFullDisplayDate
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(
    uiState: PlannerUiState,
    onAddRoutine: () -> Unit,
    onEditRoutine: (HabitRoutine) -> Unit,
    onRequestDeleteRoutine: (HabitRoutine) -> Unit,
    onConfirmDeleteRoutine: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onOpenTemplates: () -> Unit,
    onDismissTemplates: () -> Unit,
    onSelectTemplate: (RoutineTemplate) -> Unit,
    onDialogNameChange: (String) -> Unit,
    onDialogDescriptionChange: (String) -> Unit,
    onDialogIconSelected: (HabitIcon) -> Unit,
    onDialogColorSelected: (HabitColor) -> Unit,
    onDialogStartTimeChange: (LocalTime) -> Unit,
    onDialogEndTimeChange: (LocalTime) -> Unit,
    onSaveRoutine: () -> Unit,
    onDismissEditorDialog: () -> Unit,
    onMoveRoutineUp: (Long) -> Unit,
    onMoveRoutineDown: (Long) -> Unit,
    onMoveHabitUp: (RoutinePlannerGroup, Long) -> Unit,
    onMoveHabitDown: (RoutinePlannerGroup, Long) -> Unit,
    onRequestMoveHabit: (Habit) -> Unit,
    onAssignHabitToRoutine: (Long, Long?) -> Unit,
    onDismissMoveHabitDialog: () -> Unit,
    onToggleHabit: (Long) -> Unit,
    onEditHabit: (Long) -> Unit,
    onRequestCompleteRoutine: (RoutinePlannerGroup) -> Unit,
    onConfirmCompleteRoutine: () -> Unit,
    onDismissCompleteRoutineDialog: () -> Unit,
    onFeedbackShown: () -> Unit,
    onOpenProgressDialog: (Long) -> Unit = {},
    onDismissProgressDialog: () -> Unit = {},
    onAddProgressEntry: (Long, Long, String) -> Unit = { _, _, _ -> },
    onUpdateProgressEntry: (Long, Long, String) -> Unit = { _, _, _ -> },
    onDeleteProgressEntry: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.feedbackMessage) {
        val message = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onFeedbackShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.planner_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = uiState.today.toFullDisplayDate(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.errorMessage != null -> {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(innerPadding)
                        .padding(20.dp),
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

            else -> {
                val snapshot = uiState.snapshot
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onAddRoutine,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_add),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.planner_action_add_routine), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenTemplates,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = stringResource(R.string.planner_action_templates), maxLines = 1)
                            }
                        }
                    }

                    if (snapshot != null) {
                        item(key = "summary") {
                            PlannerSummaryCard(snapshot = snapshot)
                        }

                        if (snapshot.currentRoutine != null || snapshot.upcomingRoutine != null) {
                            item(key = "now_next") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    snapshot.currentRoutine?.let { current ->
                                        RoutineHighlightChip(
                                            badge = stringResource(R.string.planner_now_label),
                                            routine = current,
                                            isHighlighted = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    snapshot.upcomingRoutine?.let { upcoming ->
                                        RoutineHighlightChip(
                                            badge = stringResource(R.string.planner_upcoming_label),
                                            routine = upcoming,
                                            isHighlighted = false,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        if (snapshot.routineGroups.isEmpty()) {
                            item(key = "empty_routines") {
                                ModernEmptyState(
                                    iconRes = R.drawable.ic_nav_planner,
                                    title = stringResource(R.string.planner_empty_routines_title),
                                    body = stringResource(R.string.planner_empty_routines_body),
                                    actionLabel = stringResource(R.string.planner_action_add_routine),
                                    onAction = onAddRoutine
                                )
                            }
                        }

                        items(
                            items = snapshot.routineGroups,
                            key = { "routine_${it.routine?.id ?: 0L}" }
                        ) { group ->
                            val routine = group.routine ?: return@items
                            val routineIndex = snapshot.routineGroups.indexOfFirst { it.routine?.id == routine.id }
                            RoutineGroupCard(
                                group = group,
                                canMoveRoutineUp = routineIndex > 0,
                                canMoveRoutineDown = routineIndex < snapshot.routineGroups.lastIndex,
                                onMoveRoutineUp = { onMoveRoutineUp(routine.id) },
                                onMoveRoutineDown = { onMoveRoutineDown(routine.id) },
                                onEditRoutine = { onEditRoutine(routine) },
                                onDeleteRoutine = { onRequestDeleteRoutine(routine) },
                                onCompleteRoutine = { onRequestCompleteRoutine(group) },
                                onMoveHabitUp = { habitId -> onMoveHabitUp(group, habitId) },
                                onMoveHabitDown = { habitId -> onMoveHabitDown(group, habitId) },
                                onRequestMoveHabit = onRequestMoveHabit,
                                onToggleHabit = onToggleHabit,
                                onOpenProgress = onOpenProgressDialog,
                                onEditHabit = onEditHabit
                            )
                        }

                        snapshot.unassignedGroup?.let { unassigned ->
                            item(key = "unassigned_group") {
                                RoutineGroupCard(
                                    group = unassigned,
                                    canMoveRoutineUp = false,
                                    canMoveRoutineDown = false,
                                    onMoveRoutineUp = {},
                                    onMoveRoutineDown = {},
                                    onEditRoutine = {},
                                    onDeleteRoutine = {},
                                    onCompleteRoutine = { onRequestCompleteRoutine(unassigned) },
                                    onMoveHabitUp = { habitId -> onMoveHabitUp(unassigned, habitId) },
                                    onMoveHabitDown = { habitId -> onMoveHabitDown(unassigned, habitId) },
                                    onRequestMoveHabit = onRequestMoveHabit,
                                    onToggleHabit = onToggleHabit,
                                    onOpenProgress = onOpenProgressDialog,
                                    onEditHabit = onEditHabit
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.editorDialog?.let { dialog ->
        RoutineEditorDialog(
            state = dialog,
            onNameChange = onDialogNameChange,
            onDescriptionChange = onDialogDescriptionChange,
            onIconSelected = onDialogIconSelected,
            onColorSelected = onDialogColorSelected,
            onStartTimeChange = onDialogStartTimeChange,
            onEndTimeChange = onDialogEndTimeChange,
            onSave = onSaveRoutine,
            onDismiss = onDismissEditorDialog
        )
    }

    if (uiState.showTemplatePicker) {
        RoutineTemplatePickerDialog(
            templates = RoutineTemplate.BUILT_IN_TEMPLATES,
            onSelectTemplate = onSelectTemplate,
            onDismiss = onDismissTemplates
        )
    }

    uiState.pendingDeleteRoutine?.let { routine ->
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            title = { Text(text = stringResource(R.string.planner_delete_routine_title)) },
            text = { Text(text = stringResource(R.string.planner_delete_routine_body, routine.name)) },
            confirmButton = {
                TextButton(onClick = onConfirmDeleteRoutine) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteDialog) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    uiState.pendingCompleteGroup?.let { group ->
        val label = group.routine?.name ?: stringResource(R.string.planner_unassigned_title)
        AlertDialog(
            onDismissRequest = onDismissCompleteRoutineDialog,
            title = { Text(text = stringResource(R.string.planner_complete_routine_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.planner_complete_routine_body,
                        group.eligibleIncompleteIds.size,
                        label
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmCompleteRoutine) {
                    Text(text = stringResource(R.string.planner_action_complete_routine))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCompleteRoutineDialog) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    uiState.pendingMoveHabit?.let { habit ->
        MoveHabitToRoutineDialog(
            habit = habit,
            routines = uiState.allRoutines,
            onAssign = { targetRoutineId -> onAssignHabitToRoutine(habit.id, targetRoutineId) },
            onDismiss = onDismissMoveHabitDialog
        )
    }

    val dialogItem = uiState.progressDialogHabitId?.let { id ->
        val snap = uiState.snapshot ?: return@let null
        (snap.routineGroups.flatMap { it.habits } + (snap.unassignedGroup?.habits ?: emptyList()))
            .firstOrNull { it.habit.id == id }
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
private fun PlannerSummaryCard(snapshot: DailyPlannerSnapshot) {
    val targetFraction = (snapshot.summary.completionPercent / 100f).coerceIn(0f, 1f)
    val allDone = snapshot.remainingScheduledCount == 0 && snapshot.summary.scheduledTodayCount > 0

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (allDone) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (allDone) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        ),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedProgressRing(
                progressFraction = targetFraction,
                percent = if (snapshot.summary.scheduledTodayCount > 0) snapshot.summary.completionPercent else null,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                size = 76.dp,
                strokeWidth = 8.dp,
                subtitle = if (snapshot.summary.scheduledTodayCount > 0) {
                    "${snapshot.summary.completedTodayCount}/${snapshot.summary.scheduledTodayCount}"
                } else {
                    null
                }
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (allDone) {
                        stringResource(R.string.planner_summary_done_all)
                    } else {
                        "${snapshot.summary.completedTodayCount} of ${snapshot.summary.scheduledTodayCount} completed"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (allDone) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = stringResource(R.string.planner_summary_remaining, snapshot.remainingScheduledCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                AnimatedHabitProgressBar(
                    progressFraction = targetFraction,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    height = 6.dp
                )
            }
        }
    }
}

@Composable
private fun RoutineHighlightChip(
    badge: String,
    routine: HabitRoutine,
    isHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isHighlighted) {
            routine.color.toAccentColor().copy(alpha = 0.18f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isHighlighted) routine.color.toAccentColor() else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = routine.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${routine.startTime.toDisplayTime()} – ${routine.endTime.toDisplayTime()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RoutineGroupCard(
    group: RoutinePlannerGroup,
    canMoveRoutineUp: Boolean,
    canMoveRoutineDown: Boolean,
    onMoveRoutineUp: () -> Unit,
    onMoveRoutineDown: () -> Unit,
    onEditRoutine: () -> Unit,
    onDeleteRoutine: () -> Unit,
    onCompleteRoutine: () -> Unit,
    onMoveHabitUp: (Long) -> Unit,
    onMoveHabitDown: (Long) -> Unit,
    onRequestMoveHabit: (Habit) -> Unit,
    onToggleHabit: (Long) -> Unit,
    onOpenProgress: (Long) -> Unit,
    onEditHabit: (Long) -> Unit
) {
    val routine = group.routine
    val title = routine?.name ?: stringResource(R.string.planner_unassigned_title)
    val accent = routine?.color?.toAccentColor() ?: MaterialTheme.colorScheme.primary
    val motion = LocalMotionConfig.current
    // Start empty routine cards collapsed so the planner stays compact and scannable.
    var expanded by remember(routine?.id ?: -1L, group.habits.isEmpty()) {
        mutableStateOf(group.habits.isNotEmpty() || group.isCurrent)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(motion.snappySpring()),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (group.isCurrent) {
                accent.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (routine != null) {
                    HabitIconBadge(icon = routine.icon, color = routine.color, size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (group.isCurrent) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accent.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = stringResource(R.string.planner_now_label),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    val meta = buildString {
                        if (routine != null) {
                            append("${routine.startTime.toDisplayTime()} – ${routine.endTime.toDisplayTime()}")
                            if (routine.crossesMidnight) append(" (+1d)")
                            append(" • ")
                        }
                        if (group.scheduledCount > 0) {
                            append("${group.completedCount}/${group.scheduledCount} (${group.completionPercent}%)")
                        } else {
                            append("No habits due")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    painter = painterResource(
                        if (expanded) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down
                    ),
                    contentDescription = if (expanded) "Collapse routine" else "Expand routine",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (group.scheduledCount > 0) {
                AnimatedHabitProgressBar(
                    progressFraction = group.completionPercent / 100f,
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                    height = 6.dp
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(MotionSpec.standardTween(MotionSpec.FAST_MS)) +
                    expandVertically(MotionSpec.softSpring()),
                exit = fadeOut(MotionSpec.standardTween(MotionSpec.FAST_MS)) +
                    shrinkVertically(MotionSpec.softSpring())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (group.eligibleIncompleteIds.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = onCompleteRoutine,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${stringResource(R.string.planner_action_complete_routine)} (${group.eligibleIncompleteIds.size})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        if (routine != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onMoveRoutineUp, enabled = canMoveRoutineUp) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_arrow_up),
                                        contentDescription = stringResource(R.string.cd_move_routine_up, routine.name),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = onMoveRoutineDown, enabled = canMoveRoutineDown) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_arrow_down),
                                        contentDescription = stringResource(R.string.cd_move_routine_down, routine.name),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = onEditRoutine) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_edit),
                                        contentDescription = stringResource(R.string.action_edit),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = onDeleteRoutine) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (group.habits.isEmpty()) {
                        Text(
                            text = stringResource(R.string.planner_empty_group_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        group.habits.forEachIndexed { index, item ->
                            PlannerHabitRow(
                                item = item,
                                canMoveUp = index > 0,
                                canMoveDown = index < group.habits.lastIndex,
                                onMoveUp = { onMoveHabitUp(item.habit.id) },
                                onMoveDown = { onMoveHabitDown(item.habit.id) },
                                onMoveToRoutine = { onRequestMoveHabit(item.habit) },
                                onToggle = {
                                    if (item.habit.trackingType.isMeasurable) {
                                        onOpenProgress(item.habit.id)
                                    } else {
                                        onToggleHabit(item.habit.id)
                                    }
                                },
                                onOpenProgress = { onOpenProgress(item.habit.id) },
                                onEdit = { onEditHabit(item.habit.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannerHabitRow(
    item: HabitWithProgress,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveToRoutine: () -> Unit,
    onToggle: () -> Unit,
    onOpenProgress: () -> Unit,
    onEdit: () -> Unit
) {
    val habit = item.habit
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitIconBadge(icon = habit.icon, color = habit.color, size = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium,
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
                    val meta = buildList {
                        add(habit.categoryName)
                        habit.reminderTime?.let { add(it.toDisplayTime()) }
                    }.joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
                Spacer(modifier = Modifier.height(6.dp))
                MeasurableProgressInline(
                    habit = habit,
                    summary = summary,
                    onOpenEntries = onOpenProgress
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onMoveToRoutine) {
                    Text(
                        text = stringResource(R.string.planner_action_move_to_routine),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_up),
                        contentDescription = stringResource(R.string.cd_move_habit_up, habit.name),
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_down),
                        contentDescription = stringResource(R.string.cd_move_habit_down, habit.name),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RoutineEditorDialog(
    state: RoutineEditorDialogState,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onIconSelected: (HabitIcon) -> Unit,
    onColorSelected: (HabitColor) -> Unit,
    onStartTimeChange: (LocalTime) -> Unit,
    onEndTimeChange: (LocalTime) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val crossesMidnight = (state.endTime.hour * 60 + state.endTime.minute) <
        (state.startTime.hour * 60 + state.startTime.minute)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (state.editingRoutineId == null) {
                    stringResource(R.string.planner_routine_dialog_create)
                } else {
                    stringResource(R.string.planner_routine_dialog_edit)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.planner_routine_label_name)) },
                    isError = state.nameError != null,
                    supportingText = state.nameError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.description,
                    onValueChange = onDescriptionChange,
                    label = { Text(stringResource(R.string.planner_routine_label_description)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onStartTimeChange(LocalTime.of(h, m)) },
                                state.startTime.hour,
                                state.startTime.minute,
                                false
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.planner_routine_label_start), style = MaterialTheme.typography.labelSmall)
                            Text(state.startTime.toDisplayTime(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onEndTimeChange(LocalTime.of(h, m)) },
                                state.endTime.hour,
                                state.endTime.minute,
                                false
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.planner_routine_label_end), style = MaterialTheme.typography.labelSmall)
                            Text(state.endTime.toDisplayTime(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (state.timeError != null) {
                    Text(
                        text = state.timeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (crossesMidnight) {
                    Text(
                        text = stringResource(R.string.planner_routine_cross_midnight_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(stringResource(R.string.editor_label_icon), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HabitIcon.entries) { icon ->
                        val selected = icon == state.icon
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { onIconSelected(icon) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(icon.toDrawableRes()),
                                contentDescription = icon.label,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Text(stringResource(R.string.editor_label_color), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HabitColor.entries) { color ->
                        val selected = color == state.color
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color.toAccentColor())
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { onColorSelected(color) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !state.isSaving) {
                Text(text = stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun RoutineTemplatePickerDialog(
    templates: List<RoutineTemplate>,
    onSelectTemplate: (RoutineTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.planner_templates_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.planner_templates_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                templates.forEach { template ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTemplate(template) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HabitIconBadge(icon = template.icon, color = template.color, size = 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = template.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${template.startTime.toDisplayTime()} – ${template.endTime.toDisplayTime()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun MoveHabitToRoutineDialog(
    habit: Habit,
    routines: List<HabitRoutine>,
    onAssign: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.planner_move_dialog_title, habit.name)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onAssign(null) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (habit.routineId == null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.planner_move_unassigned),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                routines.forEach { routine ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onAssign(routine.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (habit.routineId == routine.id) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HabitIconBadge(icon = routine.icon, color = routine.color, size = 28.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = routine.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${routine.startTime.toDisplayTime()} – ${routine.endTime.toDisplayTime()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        }
    )
}
