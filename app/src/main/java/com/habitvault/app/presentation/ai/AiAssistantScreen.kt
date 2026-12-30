package com.habitvault.app.presentation.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.ai.AiCoachingStyle
import com.habitvault.app.domain.ai.AiDifficulty
import com.habitvault.app.domain.ai.AiFocusArea
import com.habitvault.app.domain.ai.AiHabitSuggestion
import com.habitvault.app.domain.ai.AiPreferences
import com.habitvault.app.domain.ai.AiRoutineSuggestion
import com.habitvault.app.domain.ai.AiSuggestionFrequency
import com.habitvault.app.domain.ai.InsightSeverity
import com.habitvault.app.domain.ai.LocalInsightItem
import com.habitvault.app.domain.model.HabitProgressFormat
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.LocalMotionConfig
import com.habitvault.app.presentation.common.ModernEmptyState
import com.habitvault.app.presentation.common.MotionSpec
import com.habitvault.app.presentation.common.toDisplayTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    uiState: AiAssistantUiState,
    onBack: () -> Unit,
    onSelectTab: (AiAssistantTab) -> Unit,
    onUpdatePreferences: ((AiPreferences) -> AiPreferences) -> Unit,
    onResetPreferences: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onRemoveApiKey: () -> Unit,
    onTestConnection: () -> Unit,
    onGenerateHabits: (String) -> Unit,
    onApproveHabit: (AiHabitSuggestion, String, String) -> Unit,
    onRejectHabit: (String) -> Unit,
    onGenerateRoutine: (String) -> Unit,
    onApproveRoutine: (AiRoutineSuggestion, String, String) -> Unit,
    onRejectRoutine: () -> Unit,
    onAskCoach: (String) -> Unit,
    onGenerateWeeklySummary: () -> Unit,
    onClearSuggestions: () -> Unit,
    onFeedbackShown: () -> Unit,
    onErrorShown: () -> Unit,
    onOpenWeeklyReview: () -> Unit = {},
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
                title = {
                    Column {
                        Text(text = "Insights & AI Assistant", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (uiState.configuration.isReady) "Offline Insights + Cloud AI Ready"
                            else "Offline Local Insights Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painter = painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState.habitSuggestions.isNotEmpty() || uiState.routineSuggestion != null ||
                        uiState.coachAnswer != null || uiState.weeklySummary != null
                    ) {
                        TextButton(onClick = onClearSuggestions) { Text("Clear") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                AiAssistantTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = uiState.selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(index, AiAssistantTab.entries.size)
                    ) {
                        Text(text = tab.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            if (uiState.isCloudBusy) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Contacting configured cloud AI endpoint…", style = MaterialTheme.typography.bodySmall)
                }
            }

            val motion = LocalMotionConfig.current
            AnimatedContent(
                targetState = uiState.selectedTab,
                transitionSpec = {
                    fadeIn(motion.standardTween(MotionSpec.FAST_MS)) togetherWith
                        fadeOut(motion.standardTween(MotionSpec.FAST_MS))
                },
                label = "aiTabContent"
            ) { tab ->
                when (tab) {
                    AiAssistantTab.INSIGHTS -> InsightsTabContent(
                        uiState = uiState,
                        onGenerateWeeklySummary = onGenerateWeeklySummary,
                        onGoToSetup = { onSelectTab(AiAssistantTab.SETUP) },
                        onOpenWeeklyReview = onOpenWeeklyReview
                    )
                    AiAssistantTab.BUILDER -> BuilderTabContent(
                        uiState = uiState,
                        onGenerateHabits = onGenerateHabits,
                        onApproveHabit = onApproveHabit,
                        onRejectHabit = onRejectHabit,
                        onGenerateRoutine = onGenerateRoutine,
                        onApproveRoutine = onApproveRoutine,
                        onRejectRoutine = onRejectRoutine,
                        onGoToSetup = { onSelectTab(AiAssistantTab.SETUP) }
                    )
                    AiAssistantTab.COACH -> CoachTabContent(
                        uiState = uiState,
                        onAskCoach = onAskCoach,
                        onGoToSetup = { onSelectTab(AiAssistantTab.SETUP) }
                    )
                    AiAssistantTab.SETUP -> SetupTabContent(
                        uiState = uiState,
                        onUpdatePreferences = onUpdatePreferences,
                        onResetPreferences = onResetPreferences,
                        onSaveApiKey = onSaveApiKey,
                        onRemoveApiKey = onRemoveApiKey,
                        onTestConnection = onTestConnection
                    )
                }
            }
        }
    }
}

@Composable
private fun InsightsTabContent(
    uiState: AiAssistantUiState,
    onGenerateWeeklySummary: () -> Unit,
    onGoToSetup: () -> Unit,
    onOpenWeeklyReview: () -> Unit
) {
    val report = uiState.localReport
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "open_weekly_review") {
            OutlinedButton(onClick = onOpenWeeklyReview, modifier = Modifier.fillMaxWidth()) {
                Text("Open Smart Weekly Review")
            }
        }
        if (!uiState.preferences.localInsightsEnabled) {
            item {
                ModernEmptyState(
                    iconRes = R.drawable.ic_nav_analytics,
                    title = "Local Insights disabled",
                    body = "Enable Local Productivity Intelligence in the Setup tab to view offline habit and routine insights."
                )
            }
            return@LazyColumn
        }

        if (report != null) {
            item(key = "summary_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "LOCAL PRODUCTIVITY INTELLIGENCE (OFFLINE)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        val pctText = report.weeklyCompletionPercent?.let { "$it%" } ?: "—"
                        Text(
                            text = "Last 7 days: ${report.weeklyCompletedCount}/${report.weeklyScheduledCount} ($pctText)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        AnimatedHabitProgressBar(
                            progressFraction = ((report.weeklyCompletionPercent ?: 0) / 100f).coerceIn(0f, 1f),
                            color = MaterialTheme.colorScheme.primary,
                            height = 8.dp
                        )
                        Text(
                            text = "Computed deterministically on your device from Room records. No internet or AI used.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(report.insights, key = { it.id }) { item ->
                InsightCard(item)
            }

            item(key = "cloud_summary") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Optional Cloud AI Weekly Summary",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        uiState.weeklySummary?.let { summary ->
                            Text(
                                text = "Generated by ${summary.modelUsed} via ${summary.providerHost}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(text = summary.highlight, style = MaterialTheme.typography.bodyMedium)
                            summary.improvements.forEach { tip ->
                                Text(text = "• $tip", style = MaterialTheme.typography.bodySmall)
                            }
                        } ?: Text(
                            text = "Uses aggregated stats by default unless you enable detailed sharing in Setup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (uiState.configuration.isReady) {
                                Button(onClick = onGenerateWeeklySummary, enabled = !uiState.isCloudBusy) {
                                    Text(if (uiState.weeklySummary == null) "Generate summary" else "Regenerate")
                                }
                            } else {
                                OutlinedButton(onClick = onGoToSetup) {
                                    Text("Configure Cloud AI")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightCard(item: LocalInsightItem) {
    val accent = when (item.severity) {
        InsightSeverity.POSITIVE -> MaterialTheme.colorScheme.primary
        InsightSeverity.ATTENTION -> MaterialTheme.colorScheme.error
        InsightSeverity.INFO -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = item.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(text = item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.metricLabel?.let { badge ->
                Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.14f)) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BuilderTabContent(
    uiState: AiAssistantUiState,
    onGenerateHabits: (String) -> Unit,
    onApproveHabit: (AiHabitSuggestion, String, String) -> Unit,
    onRejectHabit: (String) -> Unit,
    onGenerateRoutine: (String) -> Unit,
    onApproveRoutine: (AiRoutineSuggestion, String, String) -> Unit,
    onRejectRoutine: () -> Unit,
    onGoToSetup: () -> Unit
) {
    var promptText by remember { mutableStateOf("") }
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!uiState.configuration.isReady) {
            item {
                ModernEmptyState(
                    iconRes = R.drawable.ic_habit_star,
                    title = "Cloud AI not configured",
                    body = "AI Habit Builder and Routine Builder are optional. Configure an HTTPS OpenAI-compatible endpoint and API credential in Setup.",
                    actionLabel = "Open Setup",
                    onAction = onGoToSetup
                )
            }
            return@LazyColumn
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Describe your goal or routine", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        label = { Text("e.g. Improve fitness, study consistently, reduce screen time") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onGenerateHabits(promptText) },
                            enabled = !uiState.isCloudBusy && promptText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Suggest habits") }
                        OutlinedButton(
                            onClick = { onGenerateRoutine(promptText) },
                            enabled = !uiState.isCloudBusy && promptText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Build routine") }
                    }
                    Text(
                        text = "Nothing is saved automatically. Edit, approve, or reject each suggestion below.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(uiState.habitSuggestions, key = { it.id }) { suggestion ->
            EditableHabitSuggestionCard(
                suggestion = suggestion,
                onApprove = { name, desc -> onApproveHabit(suggestion, name, desc) },
                onReject = { onRejectHabit(suggestion.id) }
            )
        }

        uiState.routineSuggestion?.let { routine ->
            item(key = "routine_preview") {
                EditableRoutineSuggestionCard(
                    suggestion = routine,
                    onApprove = { name, desc -> onApproveRoutine(routine, name, desc) },
                    onReject = onRejectRoutine
                )
            }
        }
    }
}

@Composable
private fun EditableHabitSuggestionCard(
    suggestion: AiHabitSuggestion,
    onApprove: (String, String) -> Unit,
    onReject: () -> Unit
) {
    var name by remember(suggestion.id) { mutableStateOf(suggestion.name) }
    var desc by remember(suggestion.id) { mutableStateOf(suggestion.description) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("CLOUD AI HABIT SUGGESTION", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Habit name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            val meta = buildString {
                append(suggestion.trackingType.label)
                suggestion.targetValueScaled?.let {
                    append(" • ")
                    append(HabitProgressFormat.formatScaledValue(suggestion.trackingType, it, suggestion.targetUnit))
                }
                append(" • ${suggestion.frequencyType.name}")
                suggestion.suggestedReminderTime?.let { append(" • ${it.toDisplayTime()}") }
            }
            Text(text = meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (suggestion.explanation.isNotBlank()) {
                Text(text = suggestion.explanation, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onApprove(name, desc) }, modifier = Modifier.weight(1f)) { Text("Approve & Save") }
                OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) { Text("Reject") }
            }
        }
    }
}

@Composable
private fun EditableRoutineSuggestionCard(
    suggestion: AiRoutineSuggestion,
    onApprove: (String, String) -> Unit,
    onReject: () -> Unit
) {
    var name by remember(suggestion.name) { mutableStateOf(suggestion.name) }
    var desc by remember(suggestion.name) { mutableStateOf(suggestion.description) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("CLOUD AI ROUTINE SUGGESTION", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Routine name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
            Text(
                text = "${suggestion.startTime.toDisplayTime()} – ${suggestion.endTime.toDisplayTime()}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            suggestion.activities.forEach { act ->
                Text("• ${act.title} (${act.estimatedMinutes} min)", style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onApprove(name, desc) }, modifier = Modifier.weight(1f)) { Text("Approve & Create") }
                OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) { Text("Reject") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoachTabContent(
    uiState: AiAssistantUiState,
    onAskCoach: (String) -> Unit,
    onGoToSetup: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    val prompts = listOf(
        "How can I improve consistency?",
        "Which habits am I neglecting?",
        "How should I organize my study schedule?",
        "What should I improve next week?"
    )
    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!uiState.configuration.isReady) {
            item {
                ModernEmptyState(
                    iconRes = R.drawable.ic_habit_bolt,
                    title = "Cloud AI Coach disabled",
                    body = "Configure your own API credential in Setup to ask natural-language coaching questions based on verified stats.",
                    actionLabel = "Open Setup",
                    onAction = onGoToSetup
                )
            }
            return@LazyColumn
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        prompts.forEach { chip ->
                            AssistChip(onClick = { question = chip }, label = { Text(chip, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        label = { Text("Ask your productivity coach") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onAskCoach(question) },
                        enabled = !uiState.isCloudBusy && question.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Ask Coach") }
                    Text(
                        text = if (uiState.preferences.allowDetailedHabitSharing) {
                            "Sharing detailed habit-level stats (you opted in via Setup)."
                        } else {
                            "Sharing aggregated summary stats only (default privacy mode)."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        uiState.coachAnswer?.let { answer ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("VERIFIED APP STATISTICS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                        Text(answer.verifiedStatsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("AI INTERPRETATION (${answer.modelUsed})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.tertiary)
                        Text(answer.interpretation, style = MaterialTheme.typography.bodyMedium)
                        if (answer.recommendations.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("AI RECOMMENDATIONS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                            answer.recommendations.forEach { rec -> Text("• $rec", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupTabContent(
    uiState: AiAssistantUiState,
    onUpdatePreferences: ((AiPreferences) -> AiPreferences) -> Unit,
    onResetPreferences: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onRemoveApiKey: () -> Unit,
    onTestConnection: () -> Unit
) {
    val prefs = uiState.preferences
    var endpointInput by remember(prefs.endpointUrl) { mutableStateOf(prefs.endpointUrl) }
    var modelInput by remember(prefs.modelName) { mutableStateOf(prefs.modelName) }
    var apiKeyInput by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Local Productivity Intelligence", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("Deterministic offline analytics and tips", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.localInsightsEnabled,
                            onCheckedChange = { enabled -> onUpdatePreferences { it.copy(localInsightsEnabled = enabled) } }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Cloud AI (Optional)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("Disabled by default; requires your own HTTPS endpoint & key", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.cloudAiEnabled,
                            onCheckedChange = { enabled -> onUpdatePreferences { it.copy(cloudAiEnabled = enabled) } }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Share detailed habit stats", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("Off = aggregated counts only. On = includes habit/routine names when calling Cloud AI.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.allowDetailedHabitSharing,
                            onCheckedChange = { allow -> onUpdatePreferences { it.copy(allowDetailedHabitSharing = allow) } }
                        )
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Provider & Credential (Keystore Encrypted)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    OutlinedTextField(value = endpointInput, onValueChange = { endpointInput = it }, label = { Text("HTTPS Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = modelInput, onValueChange = { modelInput = it }, label = { Text("Model name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = { onUpdatePreferences { it.copy(endpointUrl = endpointInput.trim(), modelName = modelInput.trim()) } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save endpoint & model") }
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text(if (uiState.configuration.hasApiKey) "Replace saved API key (••••••••)" else "API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onSaveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            },
                            enabled = apiKeyInput.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) { Text("Save key") }
                        OutlinedButton(
                            onClick = onRemoveApiKey,
                            enabled = uiState.configuration.hasApiKey,
                            modifier = Modifier.weight(1f)
                        ) { Text("Remove key") }
                    }
                    Button(
                        onClick = onTestConnection,
                        enabled = uiState.configuration.isReady && !uiState.isCloudBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Test connection") }
                    uiState.connectionStatusMessage?.let { status ->
                        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        text = "Privacy & Security: Credentials are encrypted with Android Keystore AES-256/GCM and excluded from backups. Client-side keys cannot be fully protected on compromised/rooted devices. Cloud requests go directly to your configured provider and are not private from that provider.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Personalisation", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text("Coaching style", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiCoachingStyle.entries.forEach { style ->
                            FilterChip(
                                selected = prefs.coachingStyle == style,
                                onClick = { onUpdatePreferences { it.copy(coachingStyle = style) } },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Text("Main focus", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiFocusArea.entries.forEach { focus ->
                            FilterChip(
                                selected = prefs.mainFocus == focus,
                                onClick = { onUpdatePreferences { it.copy(mainFocus = focus) } },
                                label = { Text(focus.label) }
                            )
                        }
                    }
                    Text("Difficulty", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiDifficulty.entries.forEach { diff ->
                            FilterChip(
                                selected = prefs.difficulty == diff,
                                onClick = { onUpdatePreferences { it.copy(difficulty = diff) } },
                                label = { Text(diff.label) }
                            )
                        }
                    }
                    Text("Suggestion frequency", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AiSuggestionFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = prefs.suggestionFrequency == freq,
                                onClick = { onUpdatePreferences { it.copy(suggestionFrequency = freq) } },
                                label = { Text(freq.label) }
                            )
                        }
                    }
                    TextButton(onClick = onResetPreferences) { Text("Reset preferences to default") }
                }
            }
        }
    }
}
