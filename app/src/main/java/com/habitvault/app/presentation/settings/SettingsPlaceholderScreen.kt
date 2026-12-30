package com.habitvault.app.presentation.settings

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.habitvault.app.R
import com.habitvault.app.data.detection.DetectionPermissionsHelper
import com.habitvault.app.data.detection.DetectionPreferences
import com.habitvault.app.data.update.ApkInstallerHelper
import com.habitvault.app.domain.detection.SUPPORTED_PAYMENT_APPS
import com.habitvault.app.domain.update.AppUpdateState
import com.habitvault.app.domain.update.UpdateStatus
import com.habitvault.app.domain.update.VerificationIntegrityMode
import com.habitvault.app.presentation.common.AnimatedHabitProgressBar
import com.habitvault.app.presentation.common.AnimatedSection
import com.habitvault.app.presentation.common.LocalAppearancePreferences
import com.habitvault.app.presentation.common.SettingsGroupCard
import com.habitvault.app.presentation.common.SettingsRowItem
import com.habitvault.app.presentation.common.SettingsSectionHeader
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPlaceholderScreen(
    uiState: SettingsUiState = SettingsUiState(),
    suggestedBackupFileName: String = "HabitVault-backup.json",
    onManageCategories: () -> Unit = {},
    onExportBackup: (Uri) -> Unit = {},
    onImportBackupSelected: (Uri) -> Unit = {},
    onConfirmRestore: () -> Unit = {},
    onDismissRestore: () -> Unit = {},
    onFeedbackShown: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onRemindLaterUpdate: () -> Unit = {},
    onAwaitingInstallPermission: () -> Unit = {},
    onInstallLaunched: () -> Unit = {},
    onInstallCancelled: () -> Unit = {},
    onInstallLaunchFailed: (String) -> Unit = {},
    onOpenAiAssistant: () -> Unit = {},
    onOpenAppearanceSettings: () -> Unit = {},
    onLoadDemoData: () -> Unit = {},
    onResetDemoData: () -> Unit = {},
    onRemoveDemoData: () -> Unit = {},
    detectionPreferences: DetectionPreferences? = null,
    onUpdateDetectionPreferences: ((DetectionPreferences) -> DetectionPreferences) -> Unit = {},
    onClearPendingDetections: () -> Unit = {},
    onOpenDetectionTestLab: () -> Unit = {},
    onOpenTestCentre: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showInstallPermissionDialog by remember { mutableStateOf(false) }
    var showRemoveDemoDialog by remember { mutableStateOf(false) }

    val versionInfo = remember(context) {
        try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName ?: "unknown"} (build $code)"
        } catch (_: Exception) {
            uiState.updateState.installedVersionName.ifBlank { "unknown" }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackupSelected(uri)
    }

    val installerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_CANCELED) {
            onInstallCancelled()
        }
    }

    val unknownAppsSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        // Return handled by MainActivity.onResume + onReturnedFromInstallPermissionSettings.
    }

    LaunchedEffect(uiState.feedbackMessage) {
        val message = uiState.feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onFeedbackShown()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedSection(index = 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = com.habitvault.app.presentation.theme.HvModuleColors.Home
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "ACCOUNT & PERSONALISATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = "HabitVault Local Profile",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "Currency: INR (₹) • Offline-first vault • Version ${uiState.updateState.installedVersionName.ifBlank { "0.39.0" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            AnimatedSection(index = 0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Categories")
                    SettingsGroupCard {
                        SettingsRowItem(
                            iconRes = R.drawable.ic_label,
                            title = stringResource(R.string.categories_title),
                            subtitle = stringResource(R.string.settings_categories_subtitle),
                            onClick = onManageCategories
                        )
                    }
                }
            }

            AnimatedSection(index = 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Insights & AI Assistant")
                    SettingsGroupCard {
                        SettingsRowItem(
                            iconRes = R.drawable.ic_habit_bolt,
                            title = "Local Insights & Optional Cloud AI",
                            subtitle = "Offline deterministic summaries, habit & routine builders, and optional Keystore-encrypted cloud AI.",
                            onClick = onOpenAiAssistant
                        )
                    }
                }
            }

            AnimatedSection(index = 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Demo Mode")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = if (uiState.demoStatus.isLoaded) "Demo data loaded" else "Demo data not loaded",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.isDemoBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                }
                            }
                            Text(
                                text = "Demo data is temporary sample information for exploring and testing HabitVault. It is separate from your personal productivity records.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.demoStatus.isLoaded) {
                                Text(
                                    text = "Status: ${uiState.demoStatus.demoHabitCount} habits • ${uiState.demoStatus.demoRoutineCount} routines • ${uiState.demoStatus.demoTransactionCount} txns • ${uiState.demoStatus.demoSavingsGoalCount} goals",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!uiState.demoStatus.isLoaded) {
                                    Button(
                                        onClick = onLoadDemoData,
                                        enabled = !uiState.isDemoBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Load Demo Data") }
                                } else {
                                    OutlinedButton(
                                        onClick = onResetDemoData,
                                        enabled = !uiState.isDemoBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Reset Demo") }
                                    Button(
                                        onClick = { showRemoveDemoDialog = true },
                                        enabled = !uiState.isDemoBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Remove Demo") }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedSection(index = 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Data & Backup")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.backup_section_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.backup_section_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { exportLauncher.launch(suggestedBackupFileName) },
                                    enabled = !uiState.isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = stringResource(R.string.action_export_backup))
                                }
                                OutlinedButton(
                                    onClick = {
                                        importLauncher.launch(
                                            arrayOf("application/json", "text/plain", "*/*")
                                        )
                                    },
                                    enabled = !uiState.isBusy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = stringResource(R.string.action_restore_backup))
                                }
                            }
                        }
                    }
                }
            }

            AnimatedSection(index = 2) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "App Updates")
                    AppUpdateCard(
                        updateState = uiState.updateState,
                        onCheckForUpdates = onCheckForUpdates,
                        onDownloadUpdate = onDownloadUpdate,
                        onRemindLater = onRemindLaterUpdate,
                        onInstallUpdate = { apkPath ->
                            val apkFile = File(apkPath)
                            if (!apkFile.isFile) {
                                onInstallLaunchFailed("Downloaded APK file is no longer available. Please download again.")
                                return@AppUpdateCard
                            }
                            if (!ApkInstallerHelper.canRequestPackageInstalls(context)) {
                                showInstallPermissionDialog = true
                                return@AppUpdateCard
                            }
                            try {
                                val installIntent = ApkInstallerHelper.createInstallIntent(context, apkFile)
                                onInstallLaunched()
                                installerLauncher.launch(installIntent)
                            } catch (e: Exception) {
                                onInstallLaunchFailed(
                                    "Unable to open installer: ${e.message ?: "Unknown error."}"
                                )
                            }
                        }
                    )
                }
            }

            AnimatedSection(index = 3) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Notifications & Reminders")
                    SettingsGroupCard {
                        SettingsRowItem(
                            iconRes = R.drawable.ic_notifications,
                            title = "Actionable habit reminders",
                            subtitle = "Configure reminder times inside each habit. Notifications support Mark Complete and Snooze 10 min, and auto-dismiss when completed in-app."
                        )
                    }
                }
            }

            AnimatedSection(index = 4) {
                val appearancePrefs = LocalAppearancePreferences.current
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "Appearance & Motion")
                    SettingsGroupCard {
                        SettingsRowItem(
                            iconRes = R.drawable.ic_habit_moon,
                            title = "Theme, animations & haptics",
                            subtitle = appearancePrefs.summaryLabel(),
                            onClick = onOpenAppearanceSettings
                        )
                    }
                }
            }

            AnimatedSection(index = 5) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader(title = "About")
                    SettingsGroupCard {
                        SettingsRowItem(
                            iconRes = R.drawable.ic_habit_star,
                            title = stringResource(R.string.app_name),
                            subtitle = "Version $versionInfo"
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        SettingsRowItem(
                            iconRes = R.drawable.ic_habit_check,
                            title = "Local-first privacy",
                            subtitle = "Habits, routines, measurable progress, transactions, budgets, and savings goals stay on your device in Room schema v9."
                        )
                    }
                }
            }

            if (detectionPreferences != null) {
                AnimatedSection(index = 5) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingsSectionHeader(title = "Diagnostics")
                        SettingsGroupCard {
                            SettingsRowItem(
                                iconRes = R.drawable.ic_habit_check,
                                title = "Test Centre",
                                subtitle = "Run on-device diagnostics, track 23 S24 device checks, and export a privacy-safe report.",
                                onClick = onOpenTestCentre
                            )
                        }
                    }
                }
                AnimatedSection(index = 5) {
                    TransactionDetectionSettingsCard(
                        preferences = detectionPreferences,
                        onUpdate = onUpdateDetectionPreferences,
                        onClearPending = onClearPendingDetections,
                        onOpenTestLab = onOpenDetectionTestLab
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showRemoveDemoDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDemoDialog = false },
            title = { Text("Remove demo data?") },
            text = {
                Text("This removes all temporary demo habits, routines, logs, and progress entries. Your personal records and reminders remain untouched.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveDemoDialog = false
                        onRemoveDemoData()
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDemoDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showInstallPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showInstallPermissionDialog = false },
            title = { Text(text = stringResource(R.string.update_install_permission_title)) },
            text = { Text(text = stringResource(R.string.update_install_permission_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showInstallPermissionDialog = false
                        onAwaitingInstallPermission()
                        try {
                            unknownAppsSettingsLauncher.launch(
                                ApkInstallerHelper.createUnknownAppsSettingsIntent(context)
                            )
                        } catch (e: Exception) {
                            onInstallLaunchFailed(
                                "Unable to open install settings: ${e.message ?: "Unknown error."}"
                            )
                        }
                    }
                ) {
                    Text(text = stringResource(R.string.update_action_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showInstallPermissionDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }

    uiState.pendingRestorePayload?.let { payload ->
        val summary = payload.toSummary()
        val exportedDateLabel = remember(summary.exportedAtEpochMillis) {
            if (summary.exportedAtEpochMillis > 0L) {
                DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault())
                    .format(
                        Instant.ofEpochMilli(summary.exportedAtEpochMillis)
                            .atZone(ZoneId.systemDefault())
                    )
            } else {
                "Unknown date"
            }
        }
        AlertDialog(
            onDismissRequest = onDismissRestore,
            title = { Text(text = stringResource(R.string.restore_dialog_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.restore_dialog_body,
                        summary.categoryCount,
                        summary.habitCount,
                        summary.archivedHabitCount,
                        summary.completionLogCount,
                        exportedDateLabel
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmRestore) {
                    Text(text = stringResource(R.string.action_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRestore) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun AppUpdateCard(
    updateState: AppUpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onRemindLater: () -> Unit,
    onInstallUpdate: (String) -> Unit
) {
    val installedLabel = updateState.installedVersionName.ifBlank { "unknown" }
    val lastCheckedLabel = remember(updateState.lastCheckEpochMillis) {
        if (updateState.lastCheckEpochMillis > 0L) {
            formatEpochMillis(updateState.lastCheckEpochMillis)
        } else {
            null
        }
    }
    val publishedLabel = remember(updateState.availableRelease?.publishedAtIso) {
        formatIsoDate(updateState.availableRelease?.publishedAtIso)
    }
    val isBusy = updateState.status == UpdateStatus.CHECKING ||
        updateState.status == UpdateStatus.DOWNLOADING ||
        updateState.status == UpdateStatus.VERIFYING

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.update_section_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.update_installed_version, installedLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            updateState.availableRelease?.let { release ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.update_latest_version, release.tagName),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                if (publishedLabel != null) {
                    Text(
                        text = stringResource(R.string.update_published_at, publishedLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (release.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8
                    )
                }
            }

            if (lastCheckedLabel != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.update_last_checked, lastCheckedLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (updateState.downloadedApkPath != null) {
                    stringResource(
                        R.string.update_apk_status_ready,
                        updateState.downloadedVersionName ?: updateState.availableRelease?.tagName.orEmpty()
                    )
                } else {
                    stringResource(R.string.update_apk_status_none)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.update_auto_check_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (updateState.status == UpdateStatus.DOWNLOADING || updateState.status == UpdateStatus.VERIFYING) {
                Spacer(modifier = Modifier.height(10.dp))
                AnimatedHabitProgressBar(
                    progressFraction = (updateState.downloadProgressPercent / 100f).coerceIn(0f, 1f),
                    color = MaterialTheme.colorScheme.primary,
                    height = 8.dp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (updateState.status == UpdateStatus.VERIFYING) {
                        "Verifying APK integrity and signature…"
                    } else {
                        "Downloading: ${updateState.downloadProgressPercent}%"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            updateState.verificationMode?.let { mode ->
                Spacer(modifier = Modifier.height(6.dp))
                val labelRes = when (mode) {
                    VerificationIntegrityMode.DIGEST_AND_SIGNATURE ->
                        R.string.update_verification_digest_and_sig
                    VerificationIntegrityMode.SIZE_ARCHIVE_AND_SIGNATURE_FALLBACK ->
                        R.string.update_verification_fallback_sig
                }
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            updateState.statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            updateState.errorMessage?.let { err ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val apkPath = updateState.downloadedApkPath
                when {
                    apkPath != null &&
                        (updateState.status == UpdateStatus.READY_TO_INSTALL ||
                            updateState.status == UpdateStatus.INSTALL_CANCELLED ||
                            updateState.status == UpdateStatus.INSTALLING) -> {
                        Button(
                            onClick = { onInstallUpdate(apkPath) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(text = stringResource(R.string.update_action_install))
                        }
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(text = stringResource(R.string.update_action_check))
                        }
                    }

                    updateState.availableRelease != null && !isBusy -> {
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(text = stringResource(R.string.update_action_download))
                        }
                        if (!updateState.isPromptDismissed) {
                            OutlinedButton(
                                onClick = onRemindLater,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = stringResource(R.string.update_action_remind_later))
                            }
                        } else {
                            OutlinedButton(
                                onClick = onCheckForUpdates,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = stringResource(R.string.update_action_check))
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onCheckForUpdates,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = stringResource(R.string.update_action_check))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionDetectionSettingsCard(
    preferences: DetectionPreferences,
    onUpdate: ((DetectionPreferences) -> DetectionPreferences) -> Unit,
    onClearPending: () -> Unit,
    onOpenTestLab: () -> Unit
) {
    val context = LocalContext.current
    var smsGranted by remember { mutableStateOf(DetectionPermissionsHelper.hasSmsPermission(context)) }
    var notifAccessGranted by remember { mutableStateOf(DetectionPermissionsHelper.hasNotificationAccess(context)) }
    var showClearDialog by remember { mutableStateOf(false) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        smsGranted = granted
        onUpdate { it.copy(smsDetectionEnabled = granted) }
    }

    val notifSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val grantedNow = DetectionPermissionsHelper.hasNotificationAccess(context)
        notifAccessGranted = grantedNow
        if (grantedNow) {
            onUpdate { it.copy(notificationDetectionEnabled = true) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SettingsSectionHeader(title = "Smart Transaction Detection")
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Local-only detection. Nothing is saved without your explicit confirmation. OTPs, PINs, passwords, and raw message text are never stored or uploaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SMS detection", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (smsGranted) "Permission granted" else "Permission required (direct GitHub APK only)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (smsGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.smsDetectionEnabled && smsGranted,
                        onCheckedChange = { enable ->
                            if (!enable) {
                                onUpdate { it.copy(smsDetectionEnabled = false) }
                            } else if (DetectionPermissionsHelper.hasSmsPermission(context)) {
                                smsGranted = true
                                onUpdate { it.copy(smsDetectionEnabled = true) }
                            } else {
                                smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notification detection", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (notifAccessGranted) "Notification Access active" else "Enable in system Notification Access",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (notifAccessGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.notificationDetectionEnabled && notifAccessGranted,
                        onCheckedChange = { enable ->
                            if (!enable) {
                                onUpdate { it.copy(notificationDetectionEnabled = false) }
                            } else if (DetectionPermissionsHelper.hasNotificationAccess(context)) {
                                notifAccessGranted = true
                                onUpdate { it.copy(notificationDetectionEnabled = true) }
                            } else {
                                notifSettingsLauncher.launch(DetectionPermissionsHelper.createNotificationAccessSettingsIntent())
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pause all detection", style = MaterialTheme.typography.titleSmall)
                        Text("Temporarily stop creating pending candidates", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = preferences.isPaused,
                        onCheckedChange = { paused -> onUpdate { it.copy(isPaused = paused) } }
                    )
                }
                Text("Supported payment apps", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SUPPORTED_PAYMENT_APPS.forEach { app ->
                        val active = app.packageName in preferences.enabledNotificationPackages
                        FilterChip(
                            selected = active,
                            onClick = {
                                onUpdate { current ->
                                    val updated = current.enabledNotificationPackages.toMutableSet()
                                    if (active) updated.remove(app.packageName) else updated.add(app.packageName)
                                    current.copy(enabledNotificationPackages = updated)
                                }
                            },
                            label = { Text(app.displayName, maxLines = 1) }
                        )
                    }
                }
                Text(
                    text = "Samsung One UI tip: set HabitVault battery usage to Unrestricted and exclude it from Sleeping apps for reliable listener delivery. Note: RECEIVE_SMS is restricted on Google Play and intended only for direct GitHub Releases APKs.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { notifSettingsLauncher.launch(DetectionPermissionsHelper.createNotificationAccessSettingsIntent()) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Notification Access", maxLines = 1) }
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("Clear pending", maxLines = 1) }
                }
                Button(
                    onClick = onOpenTestLab,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open Test Lab (Isolated Sandbox)")
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear pending detections?") },
            text = { Text("Removes unconfirmed pending candidates without deleting any confirmed transactions.") },
            confirmButton = {
                TextButton(onClick = { showClearDialog = false; onClearPending() }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun formatEpochMillis(epochMillis: Long): String {
    return DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
}

private fun formatIsoDate(isoString: String?): String? {
    if (isoString.isNullOrBlank()) return null
    return try {
        val instant = Instant.parse(isoString)
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
            .format(instant.atZone(ZoneId.systemDefault()))
    } catch (_: Exception) {
        isoString
    }
}
