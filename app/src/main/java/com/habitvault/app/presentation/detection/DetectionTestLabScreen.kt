package com.habitvault.app.presentation.detection

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.data.detection.DetectionPermissionsHelper
import com.habitvault.app.data.detection.DetectionPreferences
import com.habitvault.app.data.detection.DetectionTestLabEngine
import com.habitvault.app.data.detection.TestLabCategory
import com.habitvault.app.data.detection.TestLabResult
import com.habitvault.app.data.detection.TestLabRunSummary
import com.habitvault.app.data.detection.TestLabStatus
import com.habitvault.app.presentation.common.BentoCard
import com.habitvault.app.presentation.common.GradientHeroCard
import com.habitvault.app.presentation.theme.HvAmber
import com.habitvault.app.presentation.theme.HvCoral
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvIndigo
import com.habitvault.app.presentation.theme.HvPurple
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionTestLabScreen(
    engine: DetectionTestLabEngine,
    detectionPreferences: DetectionPreferences,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRunning by remember { mutableStateOf(false) }
    var resultsMap by remember { mutableStateOf<Map<String, TestLabResult>>(emptyMap()) }
    var summary by remember { mutableStateOf<TestLabRunSummary?>(null) }
    var selectedCategory by remember { mutableStateOf<TestLabCategory?>(null) }
    var showFailedOnly by remember { mutableStateOf(false) }

    val smsGranted = remember(detectionPreferences) { DetectionPermissionsHelper.hasSmsPermission(context) }
    val notifAccessGranted = remember(detectionPreferences) { DetectionPermissionsHelper.hasNotificationAccess(context) }

    val filteredCases = remember(engine.catalog, selectedCategory, showFailedOnly, resultsMap) {
        engine.catalog.filter { tc ->
            val catOk = selectedCategory == null || tc.category == selectedCategory
            val failOk = !showFailedOnly || resultsMap[tc.id]?.status == TestLabStatus.FAILED
            catOk && failOk
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Detection Test Lab", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "test_mode_banner") {
                GradientHeroCard(colors = listOf(HvIndigo, HvPurple), modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color.White.copy(alpha = 0.22f)) {
                            Text(
                                text = "TEST MODE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = "Isolated In-Memory Sandbox",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Uses your exact production parser, classifier, deduplicator, and repositories inside a disposable in-memory Room DB. Real finances, budgets, backups, and Demo Mode are never touched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            item(key = "actions") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (isRunning) return@Button
                            isRunning = true
                            scope.launch {
                                val (list, sum) = engine.runAll()
                                resultsMap = list.associateBy { it.testCase.id }
                                summary = sum
                                isRunning = false
                            }
                        },
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(if (isRunning) "Running…" else "Run All (${engine.catalog.size})")
                    }
                    OutlinedButton(
                        onClick = {
                            resultsMap = emptyMap()
                            summary = null
                            showFailedOnly = false
                        },
                        enabled = !isRunning
                    ) {
                        Text("Clear")
                    }
                }
            }

            summary?.let { s ->
                item(key = "summary") {
                    BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            SummaryStat("Total", s.total.toString(), MaterialTheme.colorScheme.onSurface)
                            SummaryStat("Passed", s.passed.toString(), HvEmerald)
                            SummaryStat("Failed", s.failed.toString(), HvCoral)
                            SummaryStat("Skipped", s.skipped.toString(), MaterialTheme.colorScheme.onSurfaceVariant)
                            SummaryStat("Time", "${s.durationMs}ms", HvIndigo)
                        }
                    }
                }
            }

            item(key = "diagnostics") {
                DiagnosticsCard(
                    smsGranted = smsGranted,
                    notifAccessGranted = notifAccessGranted,
                    prefs = detectionPreferences
                )
            }

            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null && !showFailedOnly,
                            onClick = { selectedCategory = null; showFailedOnly = false },
                            label = { Text("All (${engine.catalog.size})") }
                        )
                        FilterChip(
                            selected = showFailedOnly,
                            onClick = { showFailedOnly = !showFailedOnly },
                            label = { Text("Failed (${summary?.failed ?: 0})") }
                        )
                        TestLabCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                label = { Text(cat.label, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            if (filteredCases.isEmpty()) {
                item(key = "no_matches") {
                    BentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (showFailedOnly) "Zero failed tests!" else "No tests match this filter.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(filteredCases, key = { it.id }) { tc ->
                    val res = resultsMap[tc.id]
                    TestCaseCard(
                        title = tc.title,
                        categoryLabel = tc.category.label,
                        description = tc.description,
                        samplePayload = tc.samplePayload,
                        result = res,
                        enabled = !isRunning,
                        onRun = {
                            isRunning = true
                            scope.launch {
                                val single = engine.runSingle(tc.id)
                                val updated = resultsMap.toMutableMap().apply { put(tc.id, single) }
                                resultsMap = updated
                                val allList = updated.values.toList()
                                summary = engine.summarize(allList, allList.sumOf { it.durationMs })
                                isRunning = false
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = color
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DiagnosticsCard(
    smsGranted: Boolean,
    notifAccessGranted: Boolean,
    prefs: DetectionPreferences
) {
    BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Text("Live Device Diagnostics", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text(
            text = "Real Android events only — simulated tests never update these timestamps.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        DiagnosticRow("SMS permission", if (smsGranted) "Granted" else "Denied", smsGranted)
        DiagnosticRow("Notification Access", if (notifAccessGranted) "Enabled" else "Disabled", notifAccessGranted)
        DiagnosticRow("SMS preference", if (prefs.smsDetectionEnabled) "Enabled" else "Disabled", prefs.smsDetectionEnabled)
        DiagnosticRow("Notification preference", if (prefs.notificationDetectionEnabled) "Enabled" else "Disabled", prefs.notificationDetectionEnabled)
        DiagnosticRow("Detection state", if (prefs.isPaused) "Paused" else "Active", !prefs.isPaused)
        DiagnosticRow("Last real SMS event", formatDiagTime(prefs.lastRealSmsEventEpochMillis), prefs.lastRealSmsEventEpochMillis != null)
        DiagnosticRow("Last real notification", formatDiagTime(prefs.lastRealNotificationEventEpochMillis), prefs.lastRealNotificationEventEpochMillis != null)
        DiagnosticRow("Last real parsed tx", formatDiagTime(prefs.lastRealParsedEpochMillis), prefs.lastRealParsedEpochMillis != null)
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String, positive: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (positive) HvEmerald else HvAmber
        )
    }
}

@Composable
private fun TestCaseCard(
    title: String,
    categoryLabel: String,
    description: String,
    samplePayload: String,
    result: TestLabResult?,
    enabled: Boolean,
    onRun: () -> Unit
) {
    val dotColor = when (result?.status) {
        TestLabStatus.PASSED -> HvEmerald
        TestLabStatus.FAILED -> HvCoral
        TestLabStatus.SKIPPED -> HvAmber
        else -> MaterialTheme.colorScheme.outline
    }
    BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$categoryLabel • $description", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            TextButton(onClick = onRun, enabled = enabled) {
                Text("Run")
            }
        }
        if (samplePayload.isNotBlank()) {
            Text(
                text = "“$samplePayload”",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        result?.let {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${it.status.name} (${it.durationMs}ms): ${it.message}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = dotColor
            )
        }
    }
}

private fun formatDiagTime(epochMillis: Long?): String {
    if (epochMillis == null || epochMillis <= 0L) return "None yet"
    return DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
}
