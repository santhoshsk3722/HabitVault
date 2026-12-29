package com.habitvault.app.presentation.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.data.timer.HabitTimerStore
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitProgressEntry
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.model.MeasurableProgressSummary
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AnimatedHabitProgressBar(
    progressFraction: Float,
    color: Color,
    trackColor: Color = color.copy(alpha = 0.16f),
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) MotionSpec.standardTween(0) else MotionSpec.progressTween(),
        label = "habitProgressBar"
    )
    LinearProgressIndicator(
        progress = { animated },
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2)),
        color = color,
        trackColor = trackColor,
        strokeCap = StrokeCap.Round
    )
}

@Composable
fun AnimatedPercentText(
    percent: Int,
    color: Color,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineMedium.copy(
        fontWeight = FontWeight.Bold
    ),
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedContent(
        targetState = percent,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(MotionSpec.standardTween(0)) togetherWith fadeOut(MotionSpec.standardTween(0))
            } else {
                (fadeIn(MotionSpec.standardTween(MotionSpec.FAST_MS)) + slideInVertically { it / 4 }) togetherWith
                    (fadeOut(MotionSpec.standardTween(MotionSpec.FAST_MS)) + slideOutVertically { -it / 4 })
            }
        },
        modifier = modifier,
        label = "animatedPercent"
    ) { value ->
        Text(
            text = "$value%",
            style = style,
            color = color
        )
    }
}

@Composable
fun MeasurableProgressInline(
    habit: Habit,
    summary: MeasurableProgressSummary,
    onOpenEntries: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = habit.color.toAccentColor()
    val barColor by animateColorAsState(
        targetValue = if (summary.isTargetReached) MaterialTheme.colorScheme.primary else accent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "measurableBarColor"
    )
    val currentText = HabitProgressFormat.formatScaledValue(
        trackingType = summary.trackingType,
        valueScaled = summary.currentTotalScaled,
        unit = habit.targetUnit
    )
    val targetText = HabitProgressFormat.formatScaledValue(
        trackingType = summary.trackingType,
        valueScaled = summary.targetValueScaled,
        unit = habit.targetUnit
    )
    val accessibilityLabel = "$currentText of $targetText, ${summary.rawPercent} percent. Tap to log progress."

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenEntries)
            .semantics(mergeDescendants = true) {
                contentDescription = accessibilityLabel
            }
            .animateContentSize()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$currentText / $targetText",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (summary.isOverachieved) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    barColor.copy(alpha = 0.14f)
                }
            ) {
                Text(
                    text = if (summary.isOverachieved) "${summary.rawPercent}% ★" else "${summary.rawPercent}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (summary.isOverachieved) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        barColor
                    },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        AnimatedHabitProgressBar(
            progressFraction = summary.clampedPercent / 100f,
            color = barColor,
            height = 7.dp
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressEntryDialog(
    habit: Habit,
    date: LocalDate,
    summary: MeasurableProgressSummary?,
    entries: List<HabitProgressEntry>,
    onAddEntry: (valueScaled: Long, note: String) -> Unit,
    onUpdateEntry: (entryId: Long, valueScaled: Long, note: String) -> Unit,
    onDeleteEntry: (entryId: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val timerStore = remember(context) { HabitTimerStore(context) }

    var inputText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var editingEntry by remember { mutableStateOf<HabitProgressEntry?>(null) }

    // Timer state backed by HabitTimerStore so it survives backgrounding and process death.
    var timerSnapshot by remember(habit.id, date) {
        mutableStateOf(timerStore.read()?.takeIf { it.habitId == habit.id && it.date == date })
    }
    var liveNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(timerSnapshot?.isRunning) {
        while (timerSnapshot?.isRunning == true) {
            liveNowMillis = System.currentTimeMillis()
            delay(500L)
        }
    }

    val isDuration = habit.trackingType == HabitTrackingType.DURATION
    val quickAdds: List<Pair<String, Long>> = remember(habit.trackingType, habit.targetUnit) {
        when (habit.trackingType) {
            HabitTrackingType.DURATION -> listOf(
                "+5m" to 5L * 60L,
                "+15m" to 15L * 60L,
                "+30m" to 30L * 60L,
                "+60m" to 60L * 60L
            )
            HabitTrackingType.NUMERIC -> when (habit.targetUnit.lowercase()) {
                "ml" -> listOf("+250" to 250_000L, "+500" to 500_000L, "+1000" to 1_000_000L)
                "steps" -> listOf("+1000" to 1_000_000L, "+2500" to 2_500_000L, "+5000" to 5_000_000L)
                "pages" -> listOf("+5" to 5_000L, "+10" to 10_000L, "+20" to 20_000L)
                "₹", "$", "€" -> listOf("+50" to 50_000L, "+100" to 100_000L, "+500" to 500_000L)
                else -> listOf("+1" to 1_000L, "+5" to 5_000L, "+10" to 10_000L)
            }
            HabitTrackingType.STANDARD -> emptyList()
        }
    }

    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(text = habit.name, style = MaterialTheme.typography.titleLarge)
                if (summary != null) {
                    val cur = HabitProgressFormat.formatScaledValue(habit.trackingType, summary.currentTotalScaled, habit.targetUnit)
                    val tgt = HabitProgressFormat.formatScaledValue(habit.trackingType, summary.targetValueScaled, habit.targetUnit)
                    Text(
                        text = "$cur / $tgt (${summary.rawPercent}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (summary != null) {
                    AnimatedHabitProgressBar(
                        progressFraction = summary.clampedPercent / 100f,
                        color = if (summary.isTargetReached) MaterialTheme.colorScheme.primary else habit.color.toAccentColor(),
                        height = 10.dp
                    )
                }

                // Built-in lifecycle-safe timer for DURATION habits (no foreground service required).
                AnimatedVisibility(visible = isDuration && editingEntry == null) {
                    val elapsed = timerSnapshot?.elapsedSecondsAt(liveNowMillis) ?: 0L
                    val isRunning = timerSnapshot?.isRunning == true
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isRunning) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = HabitProgressFormat.formatTimerClock(elapsed),
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isRunning) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!isRunning) {
                                    Button(
                                        onClick = {
                                            liveNowMillis = System.currentTimeMillis()
                                            timerSnapshot = timerStore.startOrResume(habit.id, date, liveNowMillis)
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(text = if (elapsed > 0L) "Resume" else "Start timer")
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = {
                                            liveNowMillis = System.currentTimeMillis()
                                            timerSnapshot = timerStore.pause(liveNowMillis)
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(text = "Pause")
                                    }
                                }
                                if (elapsed > 0L) {
                                    OutlinedButton(
                                        onClick = {
                                            val stopped = timerStore.stopAndClear(System.currentTimeMillis())
                                            timerSnapshot = null
                                            val seconds = stopped?.accumulatedSeconds ?: 0L
                                            if (seconds >= 1L) {
                                                onAddEntry(seconds, noteText.ifBlank { "Timer session" })
                                                noteText = ""
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(text = "Stop & save")
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.timer_background_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Quick-add chips
                if (editingEntry == null && quickAdds.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickAdds.forEach { (label, scaledAmount) ->
                            AssistChip(
                                onClick = { onAddEntry(scaledAmount, "") },
                                label = { Text(text = label) }
                            )
                        }
                    }
                }

                // Manual entry / edit form
                OutlinedTextField(
                    value = inputText,
                    onValueChange = {
                        inputText = it
                        inputError = null
                    },
                    label = {
                        Text(
                            text = if (isDuration) {
                                "Duration (minutes)"
                            } else {
                                "Amount (${habit.targetUnit.ifBlank { "units" }})"
                            }
                        )
                    },
                    isError = inputError != null,
                    supportingText = inputError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(text = "Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val parsed = if (isDuration) {
                                HabitProgressFormat.parseDurationMinutesToSeconds(inputText)
                            } else {
                                HabitProgressFormat.parseNumericToScaled(inputText)
                            }
                            if (parsed == null || parsed <= 0L) {
                                inputError = "Enter a valid number greater than 0."
                                return@Button
                            }
                            val currentEdit = editingEntry
                            if (currentEdit == null) {
                                onAddEntry(parsed, noteText)
                            } else {
                                onUpdateEntry(currentEdit.id, parsed, noteText)
                                editingEntry = null
                            }
                            inputText = ""
                            noteText = ""
                        }
                    ) {
                        Text(text = if (editingEntry == null) "Add entry" else "Update entry")
                    }
                    if (editingEntry != null) {
                        TextButton(
                            onClick = {
                                editingEntry = null
                                inputText = ""
                                noteText = ""
                                inputError = null
                            }
                        ) {
                            Text(text = stringResource(R.string.action_cancel))
                        }
                    }
                }

                if (entries.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Entries (${entries.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    entries.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = HabitProgressFormat.formatScaledValue(
                                        habit.trackingType,
                                        entry.valueScaled,
                                        habit.targetUnit
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                val timeText = timeFormatter.format(
                                    Instant.ofEpochMilli(entry.createdAtEpochMillis)
                                        .atZone(ZoneId.systemDefault())
                                )
                                Text(
                                    text = if (entry.note.isNotBlank()) "$timeText • ${entry.note}" else timeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingEntry = entry
                                    inputText = HabitProgressFormat.formatScaledInput(habit.trackingType, entry.valueScaled)
                                    noteText = entry.note
                                    inputError = null
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit),
                                    contentDescription = "Edit entry",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_delete),
                                    contentDescription = "Delete entry",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_ok))
            }
        }
    )
}
