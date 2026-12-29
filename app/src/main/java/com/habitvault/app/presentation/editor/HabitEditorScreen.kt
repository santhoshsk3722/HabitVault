package com.habitvault.app.presentation.editor

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.habitvault.app.R
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.reminder.ExactAlarmPromptStore
import com.habitvault.app.data.reminder.HabitNotificationHelper
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.presentation.common.DeleteHabitConfirmDialog
import com.habitvault.app.presentation.common.contrastingContentColor
import com.habitvault.app.presentation.common.toAccentColor
import com.habitvault.app.presentation.common.toContainerColor
import com.habitvault.app.presentation.common.toDisplayTime
import com.habitvault.app.presentation.common.toDrawableRes
import com.habitvault.app.presentation.common.toFullDisplayDate
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditorScreen(
    uiState: HabitEditorUiState,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCategorySelected: (Long) -> Unit,
    onRoutineSelected: (Long?) -> Unit = {},
    onIconSelected: (HabitIcon) -> Unit,
    onColorSelected: (HabitColor) -> Unit,
    onFrequencyTypeSelected: (HabitFrequencyType) -> Unit,
    onToggleWeekday: (DayOfWeek) -> Unit,
    onWeeklyTargetChange: (Int) -> Unit,
    onReminderEnabledChange: (Boolean) -> Unit,
    onReminderTimeChange: (LocalTime) -> Unit,
    onStartDateChange: (LocalDate) -> Unit,
    onTrackingTypeSelected: (HabitTrackingType) -> Unit = {},
    onTargetValueChange: (String) -> Unit = {},
    onTargetUnitChange: (String) -> Unit = {},
    onTargetDescriptionChange: (String) -> Unit = {},
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onManageCategories: () -> Unit,
    onRescheduleReminders: () -> Unit = {},
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val promptStore = remember(context) { ExactAlarmPromptStore(context) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showExactAlarmDialog by remember { mutableStateOf(false) }
    var saveAfterExactAlarmChoice by remember { mutableStateOf(false) }
    var waitingForExactAlarmSettings by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(HabitNotificationHelper.hasNotificationPermission(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(AndroidHabitReminderScheduler.canScheduleExactAlarms(context))
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        permissionDeniedOnce = !granted
    }

    fun openExactAlarmSettings() {
        promptStore.markPrompted()
        waitingForExactAlarmSettings = true
        try {
            context.startActivity(
                AndroidHabitReminderScheduler.createExactAlarmSettingsIntent(context)
            )
        } catch (_: ActivityNotFoundException) {
            waitingForExactAlarmSettings = false
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = HabitNotificationHelper.hasNotificationPermission(context)
                val exactNow = AndroidHabitReminderScheduler.canScheduleExactAlarms(context)
                val newlyGranted = exactNow && !hasExactAlarmPermission
                hasExactAlarmPermission = exactNow
                if (newlyGranted || waitingForExactAlarmSettings) {
                    waitingForExactAlarmSettings = false
                    onRescheduleReminders()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.finished) {
        if (uiState.finished) {
            onFinished()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_cancel)
                        )
                    }
                },
                title = {
                    Text(
                        text = if (uiState.isEditMode) {
                            stringResource(R.string.editor_title_edit)
                        } else {
                            stringResource(R.string.editor_title_create)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (uiState.isEditMode) {
                        IconButton(onClick = onRequestDelete) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            OutlinedTextField(
                value = uiState.name,
                onValueChange = onNameChange,
                label = { Text(stringResource(R.string.editor_label_name)) },
                placeholder = { Text(stringResource(R.string.editor_hint_name)) },
                isError = uiState.nameError != null,
                supportingText = uiState.nameError?.let { error ->
                    { Text(text = error) }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = uiState.description,
                onValueChange = onDescriptionChange,
                label = { Text(stringResource(R.string.editor_label_description)) },
                placeholder = { Text(stringResource(R.string.editor_hint_description)) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            SectionBlock(title = stringResource(R.string.editor_label_tracking_type)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    HabitTrackingType.entries.forEachIndexed { index, type ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = HabitTrackingType.entries.size
                            ),
                            selected = uiState.trackingType == type,
                            onClick = { onTrackingTypeSelected(type) },
                            label = { Text(text = type.label, maxLines = 1) }
                        )
                    }
                }
                val hintRes = when (uiState.trackingType) {
                    HabitTrackingType.STANDARD -> R.string.editor_tracking_standard_hint
                    HabitTrackingType.NUMERIC -> R.string.editor_tracking_numeric_hint
                    HabitTrackingType.DURATION -> R.string.editor_tracking_duration_hint
                }
                Text(
                    text = stringResource(hintRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedVisibility(visible = uiState.trackingType.isMeasurable) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = uiState.targetValueInput,
                            onValueChange = onTargetValueChange,
                            label = {
                                Text(
                                    text = if (uiState.trackingType == HabitTrackingType.DURATION) {
                                        "Target duration (minutes) *"
                                    } else {
                                        stringResource(R.string.editor_label_daily_target)
                                    }
                                )
                            },
                            isError = uiState.targetError != null,
                            supportingText = uiState.targetError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (uiState.trackingType == HabitTrackingType.NUMERIC) {
                            OutlinedTextField(
                                value = uiState.targetUnitInput,
                                onValueChange = onTargetUnitChange,
                                label = { Text(stringResource(R.string.editor_label_unit)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                HabitProgressFormat.COMMON_NUMERIC_UNITS.forEach { unit ->
                                    FilterChip(
                                        selected = uiState.targetUnitInput == unit,
                                        onClick = { onTargetUnitChange(unit) },
                                        label = { Text(text = unit) }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = uiState.targetDescription,
                            onValueChange = onTargetDescriptionChange,
                            label = { Text(stringResource(R.string.editor_label_target_description)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.editor_label_category),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(onClick = onManageCategories) {
                        Text(text = stringResource(R.string.action_manage))
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    uiState.categories.forEach { category ->
                        FilterChip(
                            selected = uiState.selectedCategoryId == category.id,
                            onClick = { onCategorySelected(category.id) },
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(category.icon.toDrawableRes()),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(text = category.name) }
                        )
                    }
                }
            }

            if (uiState.routines.isNotEmpty()) {
                SectionBlock(title = stringResource(R.string.editor_label_routine)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = uiState.selectedRoutineId == null,
                            onClick = { onRoutineSelected(null) },
                            label = { Text(text = stringResource(R.string.editor_routine_none)) }
                        )
                        uiState.routines.forEach { routine ->
                            FilterChip(
                                selected = uiState.selectedRoutineId == routine.id,
                                onClick = { onRoutineSelected(routine.id) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(routine.icon.toDrawableRes()),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(text = routine.name) }
                            )
                        }
                    }
                }
            }

            SectionBlock(title = stringResource(R.string.editor_label_icon)) {
                val selectedAccent = uiState.color.toAccentColor()
                val selectedContainer = uiState.color.toContainerColor()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HabitIcon.entries.forEach { icon ->
                        val selected = uiState.icon == icon
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) selectedContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = selectedAccent,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onIconSelected(icon) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(icon.toDrawableRes()),
                                contentDescription = icon.label,
                                tint = if (selected) selectedAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            SectionBlock(title = stringResource(R.string.editor_label_color)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HabitColor.entries.forEach { color ->
                        val swatchColor = color.toAccentColor()
                        val selected = uiState.color == color
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            width = 3.dp,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            shape = CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onColorSelected(color) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_habit_check),
                                    contentDescription = color.label,
                                    tint = contrastingContentColor(swatchColor),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            SectionBlock(title = stringResource(R.string.editor_label_frequency)) {
                val options = listOf(
                    HabitFrequencyType.DAILY to stringResource(R.string.frequency_daily),
                    HabitFrequencyType.SELECTED_WEEKDAYS to stringResource(R.string.frequency_weekdays),
                    HabitFrequencyType.CUSTOM_WEEKLY to stringResource(R.string.frequency_weekly)
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (type, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size
                            ),
                            selected = uiState.frequencyType == type,
                            onClick = { onFrequencyTypeSelected(type) }
                        ) {
                            Text(text = label, maxLines = 1)
                        }
                    }
                }

                when (uiState.frequencyType) {
                    HabitFrequencyType.DAILY -> {
                        Text(
                            text = stringResource(R.string.frequency_daily_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    HabitFrequencyType.SELECTED_WEEKDAYS -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DayOfWeek.entries.forEach { day ->
                                FilterChip(
                                    selected = day in uiState.selectedDays,
                                    onClick = { onToggleWeekday(day) },
                                    label = {
                                        Text(
                                            text = day.getDisplayName(
                                                TextStyle.SHORT,
                                                Locale.getDefault()
                                            )
                                        )
                                    }
                                )
                            }
                        }
                    }

                    HabitFrequencyType.CUSTOM_WEEKLY -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.frequency_weekly_target_label),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    FilledTonalIconButton(
                                        onClick = { onWeeklyTargetChange(-1) },
                                        enabled = uiState.weeklyTargetCount > 1
                                    ) {
                                        Text(
                                            text = "−",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                    }
                                    Text(
                                        text = "${uiState.weeklyTargetCount}×",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    FilledTonalIconButton(
                                        onClick = { onWeeklyTargetChange(1) },
                                        enabled = uiState.weeklyTargetCount < 7
                                    ) {
                                        Text(
                                            text = "+",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                uiState.scheduleError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            SectionBlock(title = stringResource(R.string.editor_label_start_date)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_calendar),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = uiState.startDate.toFullDisplayDate(),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.action_change),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            SectionBlock(title = stringResource(R.string.editor_label_reminder)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_notifications),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.editor_reminder_toggle),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = uiState.reminderEnabled,
                                onCheckedChange = { enabled ->
                                    onReminderEnabledChange(enabled)
                                    if (enabled) {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !HabitNotificationHelper.hasNotificationPermission(context)
                                        ) {
                                            notificationPermissionLauncher.launch(
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        }
                                        val exactNow = AndroidHabitReminderScheduler.canScheduleExactAlarms(context)
                                        hasExactAlarmPermission = exactNow
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                            !exactNow &&
                                            !promptStore.hasPrompted()
                                        ) {
                                            saveAfterExactAlarmChoice = false
                                            showExactAlarmDialog = true
                                        }
                                    }
                                }
                            )
                        }
                        if (uiState.reminderEnabled) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showTimePicker = true }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = uiState.reminderTime.toDisplayTime(),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.action_change),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!hasNotificationPermission &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            ) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (permissionDeniedOnce) {
                                        stringResource(R.string.editor_reminder_permission_denied)
                                    } else {
                                        stringResource(R.string.editor_reminder_permission_needed)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                TextButton(
                                    onClick = {
                                        val settingsIntent = Intent(
                                            Settings.ACTION_APP_NOTIFICATION_SETTINGS
                                        ).apply {
                                            putExtra(
                                                Settings.EXTRA_APP_PACKAGE,
                                                context.packageName
                                            )
                                        }
                                        context.startActivity(settingsIntent)
                                    }
                                ) {
                                    Text(text = stringResource(R.string.action_open_notification_settings))
                                }
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                !hasExactAlarmPermission
                            ) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.editor_exact_alarm_fallback_note),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { openExactAlarmSettings() }
                                ) {
                                    Text(text = stringResource(R.string.action_allow_exact_alarms))
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.editor_reminder_exact_enabled_note),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !uiState.isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        val exactNow = AndroidHabitReminderScheduler.canScheduleExactAlarms(context)
                        hasExactAlarmPermission = exactNow
                        if (uiState.reminderEnabled &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            !exactNow &&
                            !promptStore.hasPrompted()
                        ) {
                            saveAfterExactAlarmChoice = true
                            showExactAlarmDialog = true
                        } else {
                            onSave()
                        }
                    },
                    enabled = !uiState.isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (uiState.isSaving) {
                            stringResource(R.string.action_saving)
                        } else {
                            stringResource(R.string.action_save)
                        }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = uiState.startDate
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
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onStartDateChange(picked)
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

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = uiState.reminderTime.hour,
            initialMinute = uiState.reminderTime.minute
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(text = stringResource(R.string.editor_label_reminder)) },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReminderTimeChange(
                            LocalTime.of(timePickerState.hour, timePickerState.minute)
                        )
                        showTimePicker = false
                    }
                ) {
                    Text(text = stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showExactAlarmDialog) {
        AlertDialog(
            onDismissRequest = {
                promptStore.markPrompted()
                val shouldSave = saveAfterExactAlarmChoice
                saveAfterExactAlarmChoice = false
                showExactAlarmDialog = false
                if (shouldSave) onSave()
            },
            title = { Text(text = stringResource(R.string.exact_alarm_dialog_title)) },
            text = { Text(text = stringResource(R.string.exact_alarm_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val shouldSave = saveAfterExactAlarmChoice
                        saveAfterExactAlarmChoice = false
                        showExactAlarmDialog = false
                        openExactAlarmSettings()
                        if (shouldSave) onSave()
                    }
                ) {
                    Text(text = stringResource(R.string.action_allow_exact_alarms))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        promptStore.markPrompted()
                        val shouldSave = saveAfterExactAlarmChoice
                        saveAfterExactAlarmChoice = false
                        showExactAlarmDialog = false
                        if (shouldSave) onSave()
                    }
                ) {
                    Text(text = stringResource(R.string.action_use_flexible_timing))
                }
            }
        )
    }

    if (uiState.showDeleteDialog) {
        DeleteHabitConfirmDialog(
            habitName = uiState.name.ifBlank { stringResource(R.string.editor_untitled_habit) },
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete
        )
    }
}

@Composable
private fun SectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        content()
    }
}
