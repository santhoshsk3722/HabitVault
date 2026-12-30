package com.habitvault.app.presentation.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitvault.app.domain.model.Habit
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvIndigo
import com.habitvault.app.presentation.theme.HvRadius
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusTimerBottomSheet(
    durationHabits: List<Habit>,
    onLogMinutesToHabit: (Long, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val presetsMinutes = listOf(15, 25, 45)
    var selectedMinutes by remember { mutableIntStateOf(25) }
    var remainingSeconds by remember { mutableIntStateOf(25 * 60) }
    var isRunning by remember { mutableStateOf(false) }
    var selectedHabitId by remember { mutableStateOf(durationHabits.firstOrNull()?.id) }

    LaunchedEffect(isRunning, remainingSeconds) {
        if (isRunning && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds -= 1
            if (remainingSeconds == 0) {
                isRunning = false
            }
        }
    }

    val totalSeconds = (selectedMinutes * 60).coerceAtLeast(1)
    val elapsedMinutes = ((totalSeconds - remainingSeconds) / 60).coerceAtLeast(0)
    val progress = ((totalSeconds - remainingSeconds).toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val mm = remainingSeconds / 60
    val ss = remainingSeconds % 60

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = HvRadius.BottomSheet, topEnd = HvRadius.BottomSheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Focus Timer", style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presetsMinutes.forEach { mins ->
                    FilterChip(
                        selected = selectedMinutes == mins,
                        onClick = {
                            if (!isRunning) {
                                selectedMinutes = mins
                                remainingSeconds = mins * 60
                            }
                        },
                        label = { Text("${mins}m") }
                    )
                }
            }
            Text(
                text = String.format(Locale.US, "%02d:%02d", mm, ss),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = HvIndigo
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (remainingSeconds == 0) HvEmerald else HvIndigo,
                strokeCap = StrokeCap.Round
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { isRunning = !isRunning },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(if (isRunning) "Pause" else if (remainingSeconds < totalSeconds) "Resume" else "Start")
                }
                OutlinedButton(
                    onClick = {
                        isRunning = false
                        remainingSeconds = selectedMinutes * 60
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Reset")
                }
            }
            val measurableTargets = durationHabits.filter { it.trackingType == HabitTrackingType.DURATION }
            if (measurableTargets.isNotEmpty()) {
                Text(
                    text = "Log session to duration habit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    measurableTargets.forEach { habit ->
                        FilterChip(
                            selected = selectedHabitId == habit.id,
                            onClick = { selectedHabitId = habit.id },
                            label = { Text(habit.name) }
                        )
                    }
                }
                val logMinutes = if (elapsedMinutes > 0) elapsedMinutes else selectedMinutes
                TextButton(
                    onClick = {
                        selectedHabitId?.let { id ->
                            onLogMinutesToHabit(id, logMinutes)
                            onDismiss()
                        }
                    }
                ) {
                    Text("Log ${logMinutes}m to selected habit")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
