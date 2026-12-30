package com.habitvault.app.presentation.settings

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.data.settings.AnimationIntensity
import com.habitvault.app.data.settings.AppearancePreferences
import com.habitvault.app.data.settings.ThemeMode
import com.habitvault.app.data.settings.TransitionSpeed
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.AnimatedProgressRing
import com.habitvault.app.presentation.common.LocalMotionConfig
import com.habitvault.app.presentation.common.SettingsSectionHeader
import com.habitvault.app.presentation.theme.HvRadius
import com.habitvault.app.presentation.theme.HvSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    preferences: AppearancePreferences,
    onUpdate: ((AppearancePreferences) -> AppearancePreferences) -> Unit,
    onResetToDefaults: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotionConfig.current
    var previewPercent by remember { mutableIntStateOf(72) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Appearance & Motion", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = HvSpacing.ScreenHorizontal,
                end = HvSpacing.ScreenHorizontal,
                top = HvSpacing.Sm,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(HvSpacing.Md)
        ) {
            if (motion.systemReducedMotion) {
                item(key = "system_reduced_notice") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(HvRadius.Md),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "Android's \"Remove animations\" setting is active and takes priority over app motion preferences.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            item(key = "live_preview") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(HvRadius.Hero),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(HvSpacing.Lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AnimatedProgressRing(
                            progressFraction = previewPercent / 100f,
                            percent = previewPercent,
                            size = 76.dp,
                            strokeWidth = 8.dp
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Motion Preview", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            AnimatedHabitProgressBar(
                                progressFraction = previewPercent / 100f,
                                color = MaterialTheme.colorScheme.primary,
                                height = 8.dp
                            )
                            OutlinedButton(
                                onClick = {
                                    previewPercent = when (previewPercent) {
                                        72 -> 100
                                        100 -> 35
                                        else -> 72
                                    }
                                }
                            ) { Text("Test animation") }
                        }
                    }
                }
            }

            item(key = "theme") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Theme")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(HvRadius.Lg),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ThemeMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = preferences.themeMode == mode,
                                        onClick = { onUpdate { it.copy(themeMode = mode) } },
                                        shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size)
                                    ) { Text(mode.label, maxLines = 1) }
                                }
                            }
                            Text(
                                text = "Applies immediately across all screens and persists across restarts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "motion_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Motion & Animations")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(HvRadius.Lg),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ToggleSettingRow(
                                title = "Enable animations",
                                subtitle = "Turn off for immediate transitions throughout the app.",
                                checked = preferences.animationsEnabled,
                                onCheckedChange = { enabled -> onUpdate { it.copy(animationsEnabled = enabled) } }
                            )

                            Text("Animation intensity", style = MaterialTheme.typography.labelLarge)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                AnimationIntensity.entries.forEachIndexed { idx, level ->
                                    SegmentedButton(
                                        enabled = preferences.animationsEnabled && !motion.systemReducedMotion,
                                        selected = preferences.intensity == level,
                                        onClick = { onUpdate { it.copy(intensity = level) } },
                                        shape = SegmentedButtonDefaults.itemShape(idx, AnimationIntensity.entries.size)
                                    ) { Text(level.label, maxLines = 1) }
                                }
                            }
                            Text(
                                text = preferences.intensity.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Transition speed", style = MaterialTheme.typography.labelLarge)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                TransitionSpeed.entries.forEachIndexed { idx, speed ->
                                    SegmentedButton(
                                        enabled = preferences.animationsEnabled && !motion.systemReducedMotion,
                                        selected = preferences.speed == speed,
                                        onClick = { onUpdate { it.copy(speed = speed) } },
                                        shape = SegmentedButtonDefaults.itemShape(idx, TransitionSpeed.entries.size)
                                    ) { Text(speed.label, maxLines = 1) }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "feedback_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Feedback & Milestones")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(HvRadius.Lg),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ToggleSettingRow(
                                title = "Haptic feedback",
                                subtitle = "Subtle tactile confirmation when completing habits.",
                                checked = preferences.hapticsEnabled,
                                onCheckedChange = { enabled -> onUpdate { it.copy(hapticsEnabled = enabled) } }
                            )
                            ToggleSettingRow(
                                title = "Completion celebrations",
                                subtitle = "Show milestone banner when all scheduled habits for today are done.",
                                checked = preferences.celebrationsEnabled,
                                onCheckedChange = { enabled -> onUpdate { it.copy(celebrationsEnabled = enabled) } }
                            )
                        }
                    }
                }
            }

            item(key = "reset") {
                OutlinedButton(
                    onClick = onResetToDefaults,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset appearance & motion to default")
                }
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
