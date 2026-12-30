package com.habitvault.app.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.model.DayCompletionStatus
import com.habitvault.app.domain.model.HabitColor
import com.habitvault.app.domain.model.HabitIcon
import com.habitvault.app.domain.model.WeeklyDayStatus
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HabitIconBadge(
    icon: HabitIcon,
    color: HabitColor,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val accent = color.toAccentColor()
    val container = color.toContainerColor()
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon.toDrawableRes()),
            contentDescription = icon.label,
            tint = accent,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun CompletionToggleButton(
    completed: Boolean,
    color: HabitColor,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = color.toAccentColor()
    val motion = LocalMotionConfig.current
    val haptic = LocalHapticFeedback.current
    val backgroundColor by animateColorAsState(
        targetValue = if (completed) accent else Color.Transparent,
        animationSpec = motion.snappySpring(),
        label = "completionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (completed) accent else MaterialTheme.colorScheme.outline,
        animationSpec = motion.snappySpring(),
        label = "completionBorder"
    )
    val scale by animateFloatAsState(
        targetValue = if (completed) motion.completionScale else 1f,
        animationSpec = motion.snappySpring(),
        label = "completionScale"
    )
    val checkTint = contrastingContentColor(accent)

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                this.role = Role.Checkbox
                this.toggleableState = if (completed) ToggleableState.On else ToggleableState.Off
            }
            .clickable {
                if (motion.hapticsEnabled) {
                    haptic.performHapticFeedback(
                        if (!completed) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                    )
                }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(backgroundColor)
                .border(width = 2.dp, color = borderColor, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = completed,
                enter = scaleIn(motion.snappySpring()),
                exit = scaleOut(motion.standardTween(MotionSpec.FAST_MS))
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_habit_check),
                    contentDescription = null,
                    tint = checkTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun WeeklyHistoryStrip(
    history: List<WeeklyDayStatus>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        history.forEach { dayStatus ->
            val letter = dayStatus.date.dayOfWeek
                .getDisplayName(TextStyle.NARROW, Locale.getDefault())

            val fillColor = when (dayStatus.status) {
                DayCompletionStatus.COMPLETED -> accentColor
                DayCompletionStatus.MISSED -> MaterialTheme.colorScheme.error.copy(alpha = 0.22f)
                DayCompletionStatus.SCHEDULED -> accentColor.copy(alpha = 0.16f)
                DayCompletionStatus.UNSCHEDULED,
                DayCompletionStatus.BEFORE_START,
                DayCompletionStatus.FUTURE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            }

            val borderModifier = if (dayStatus.status == DayCompletionStatus.SCHEDULED) {
                Modifier.border(1.5.dp, accentColor, CircleShape)
            } else {
                Modifier
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(fillColor)
                        .then(borderModifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (dayStatus.status == DayCompletionStatus.COMPLETED) {
                        Icon(
                            painter = painterResource(R.drawable.ic_habit_check),
                            contentDescription = null,
                            tint = contrastingContentColor(accentColor),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StreakStatChip(
    label: String,
    valueText: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.12f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.size(width = 8.dp, height = 26.dp))
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = accentColor
        )
        Spacer(modifier = Modifier.size(width = 4.dp, height = 26.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.size(width = 8.dp, height = 26.dp))
    }
}

@Composable
fun DeleteHabitConfirmDialog(
    habitName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.delete_habit_dialog_title))
        },
        text = {
            Text(text = stringResource(R.string.delete_habit_dialog_body, habitName))
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(text = stringResource(R.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        }
    )
}
