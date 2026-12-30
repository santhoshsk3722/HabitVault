package com.habitvault.app.presentation.testcentre

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.domain.testcentre.DeviceValidationCheck
import com.habitvault.app.domain.testcentre.TestCentreCategory
import com.habitvault.app.domain.testcentre.TestCentreResult
import com.habitvault.app.domain.testcentre.TestCentreStatus
import com.habitvault.app.presentation.common.BentoCard
import com.habitvault.app.presentation.common.GradientHeroCard
import com.habitvault.app.presentation.theme.HvAmber
import com.habitvault.app.presentation.theme.HvCoral
import com.habitvault.app.presentation.theme.HvEmerald
import com.habitvault.app.presentation.theme.HvIndigo
import com.habitvault.app.presentation.theme.HvPurple
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestCentreScreen(
    uiState: TestCentreUiState,
    onSelectTab: (TestCentreTab) -> Unit,
    onSelectCategory: (TestCentreCategory?) -> Unit,
    onRunAll: () -> Unit,
    onRunSingle: (String) -> Unit,
    onRerunFailed: () -> Unit,
    onCancelRun: () -> Unit,
    onUpdateDeviceCheck: (String, TestCentreStatus, String) -> Unit,
    onResetDeviceChecks: () -> Unit,
    onExportReport: (android.content.Context, android.net.Uri) -> Unit,
    onFeedbackShown: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) onExportReport(context, uri)
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onFeedbackShown()
    }

    val filteredResults = remember(uiState.results, uiState.selectedCategory) {
        uiState.results.filter { uiState.selectedCategory == null || it.category == uiState.selectedCategory }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Test Centre", style = MaterialTheme.typography.titleLarge) },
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
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero") {
                val s = uiState.summary
                GradientHeroCard(colors = listOf(HvIndigo, HvPurple), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("ON-DEVICE DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                        Text("${s.totalDurationMs}ms", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = Color.White.copy(alpha = 0.9f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        HeroMetric("PASS", s.passed, HvEmerald)
                        HeroMetric("FAIL", s.failed, HvCoral)
                        HeroMetric("WARN", s.warnings, HvAmber)
                        HeroMetric("BLOCK", s.blocked, Color.White)
                        HeroMetric("IDLE", s.notRun, Color.White.copy(alpha = 0.72f))
                    }
                    s.lastExecutedAtEpochMillis?.let { ts ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Last run: ${formatTs(ts)}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                    }
                    if (uiState.isRunning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { uiState.progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeCap = StrokeCap.Round
                        )
                        Text("Running: ${uiState.currentRunningName.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }

            item(key = "actions") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.isRunning) {
                        Button(onClick = onCancelRun, modifier = Modifier.weight(1f)) { Text("Cancel Run") }
                    } else {
                        Button(onClick = onRunAll, modifier = Modifier.weight(1f)) { Text("Run All (${uiState.summary.total})") }
                    }
                    OutlinedButton(onClick = onRerunFailed, enabled = !uiState.isRunning) { Text("Rerun Failed") }
                    OutlinedButton(onClick = { exportLauncher.launch("HabitVault-diagnostics.txt") }, enabled = !uiState.isRunning) { Text("Export") }
                }
            }

            item(key = "tabs") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    TestCentreTab.entries.forEachIndexed { idx, tab ->
                        val label = if (tab == TestCentreTab.DEVICE_VALIDATION) {
                            "Device (${uiState.deviceChecks.size})"
                        } else {
                            "Automated (${uiState.summary.total})"
                        }
                        SegmentedButton(
                            selected = uiState.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            shape = SegmentedButtonDefaults.itemShape(idx, TestCentreTab.entries.size)
                        ) { Text(label, maxLines = 1) }
                    }
                }
            }

            if (uiState.selectedTab == TestCentreTab.AUTOMATED) {
                item(key = "category_chips") {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = uiState.selectedCategory == null, onClick = { onSelectCategory(null) }, label = { Text("All") })
                        TestCentreCategory.entries.forEach { cat ->
                            FilterChip(selected = uiState.selectedCategory == cat, onClick = { onSelectCategory(cat) }, label = { Text("${cat.code}. ${cat.label}", maxLines = 1) })
                        }
                    }
                }
                items(filteredResults, key = { it.id }) { res ->
                    AutomatedResultCard(result = res, enabled = !uiState.isRunning, onRun = { onRunSingle(res.id) })
                }
            } else {
                item(key = "dv_header") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Manual checks — never auto-marked PASS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onResetDeviceChecks) { Text("Reset all") }
                    }
                }
                items(uiState.deviceChecks, key = { it.id }) { check ->
                    DeviceValidationCard(check = check, onSetStatus = { st -> onUpdateDeviceCheck(check.id, st, check.note) })
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count.toString(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"), color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun AutomatedResultCard(result: TestCentreResult, enabled: Boolean, onRun: () -> Unit) {
    val color = statusColor(result.status)
    BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("${result.id} • ${result.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${result.category.label} • ${result.description}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            TextButton(onClick = onRun, enabled = enabled) { Text("Run") }
        }
        if (result.status != TestCentreStatus.NOT_RUN) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("${result.status.label} (${result.durationMs}ms): ${result.message}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium), color = color)
            result.errorDetail?.let {
                Text("Error: $it", style = MaterialTheme.typography.labelSmall, color = HvCoral, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (result.status == TestCentreStatus.FAIL || result.status == TestCentreStatus.WARNING || result.status == TestCentreStatus.BLOCKED) {
                if (result.troubleshootingHint.isNotBlank()) {
                    Text("Tip: ${result.troubleshootingHint}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DeviceValidationCard(check: DeviceValidationCheck, onSetStatus: (TestCentreStatus) -> Unit) {
    val color = statusColor(check.status)
    BentoCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(check.number.toString().padStart(2, '0'), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = HvIndigo)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(check.title, style = MaterialTheme.typography.titleSmall)
                Text(check.instruction, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.16f)) {
                Text(check.status.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = color, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(TestCentreStatus.PASS, TestCentreStatus.FAIL, TestCentreStatus.WARNING, TestCentreStatus.BLOCKED, TestCentreStatus.NOT_RUN).forEach { st ->
                FilterChip(selected = check.status == st, onClick = { onSetStatus(st) }, label = { Text(st.label, maxLines = 1) })
            }
        }
    }
}

private fun statusColor(status: TestCentreStatus): Color = when (status) {
    TestCentreStatus.PASS -> HvEmerald
    TestCentreStatus.FAIL -> HvCoral
    TestCentreStatus.WARNING -> HvAmber
    TestCentreStatus.BLOCKED -> HvPurple
    TestCentreStatus.MANUAL_REQUIRED -> HvIndigo
    TestCentreStatus.NOT_RUN -> Color(0xFF94A3B8)
}

private fun formatTs(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("MMM d, h:mm:ss a", Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
