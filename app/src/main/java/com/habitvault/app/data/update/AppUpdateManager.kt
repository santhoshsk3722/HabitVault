package com.habitvault.app.data.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.habitvault.app.domain.update.ApkUpdateVerifier
import com.habitvault.app.domain.update.ApkVerificationResult
import com.habitvault.app.domain.update.AppUpdateState
import com.habitvault.app.domain.update.AppVersionParser
import com.habitvault.app.domain.update.GitHubRelease
import com.habitvault.app.domain.update.GitHubReleaseAsset
import com.habitvault.app.domain.update.ReleaseCheckResult
import com.habitvault.app.domain.update.UpdateConstants
import com.habitvault.app.domain.update.UpdateStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DownloadWorkOutcome {
    data class ReadyToInstall(val file: File) : DownloadWorkOutcome
    data class TransientFailure(val message: String) : DownloadWorkOutcome
    data class PermanentFailure(val message: String) : DownloadWorkOutcome
}

class AppUpdateManager(
    private val context: Context,
    private val releaseClient: ReleaseApiClient = GitHubReleaseClient(),
    private val apkVerifier: ApkUpdateVerifier = AndroidApkUpdateVerifier(context),
    private val workScheduler: UpdateWorkScheduler = WorkManagerUpdateScheduler(context),
    private val preferencesStore: UpdatePreferencesStore = UpdatePreferencesStore(context),
    private val updatesDir: File = File(context.applicationContext.cacheDir, "updates"),
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val installedVersionProvider: () -> Pair<String, Long> = { readInstalledVersion(context) },
    private val notifyNewRelease: (GitHubRelease) -> Boolean = { release ->
        UpdateNotificationHelper.showUpdateAvailableNotification(context, release)
    },
    private val notifyReadyToInstall: (String) -> Boolean = { tagName ->
        UpdateNotificationHelper.showUpdateReadyToInstallNotification(context, tagName)
    },
    private val cancelUpdateNotification: () -> Unit = {
        UpdateNotificationHelper.cancelUpdateNotification(context)
    }
) {

    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()

    private val initialVersion = installedVersionProvider()
    private val _state = MutableStateFlow(
        AppUpdateState(
            installedVersionName = initialVersion.first,
            installedVersionCode = initialVersion.second,
            lastCheckEpochMillis = preferencesStore.lastCheckEpochMillis
        )
    )
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    fun confirmInstalledVersionOnLaunch() {
        val (installedName, installedCode) = installedVersionProvider()
        val pendingTag = preferencesStore.pendingInstallTagName ?: preferencesStore.downloadedTagName
        val pendingVersion = pendingTag?.let { AppVersionParser.parseReleaseVersion(it) }
        val notifiedTag = preferencesStore.lastNotifiedTagName
        val notifiedVersion = notifiedTag?.let { AppVersionParser.parseReleaseVersion(it) }
        val installedVersion = AppVersionParser.parseInstalledVersion(installedName)

        var upgradedTo: String? = null
        val matchedPending = pendingVersion != null && installedVersion != null && installedVersion >= pendingVersion
        val matchedNotified = notifiedVersion != null && (
            (installedVersion != null && installedVersion >= notifiedVersion) ||
                (installedCode > 1L && installedCode >= notifiedVersion.toVersionCode())
            )
        if (matchedPending || matchedNotified) {
            upgradedTo = if (matchedPending) pendingTag else notifiedTag
            cleanupAllUpdateFiles()
            preferencesStore.clearDownloadedApkInfo()
            preferencesStore.clearUpdatePromptState()
            cancelUpdateNotification()
        } else {
            // Rehydrate previously verified APK if it still exists on disk.
            val savedPath = preferencesStore.downloadedApkPath
            val savedFile = savedPath?.let(::File)
            if (savedFile != null && savedFile.isFile) {
                _state.update {
                    it.copy(
                        installedVersionName = installedName,
                        installedVersionCode = installedCode,
                        lastCheckEpochMillis = preferencesStore.lastCheckEpochMillis,
                        status = UpdateStatus.READY_TO_INSTALL,
                        downloadedApkPath = savedFile.absolutePath,
                        downloadedVersionName = preferencesStore.downloadedVersionName ?: pendingTag,
                        verificationMode = preferencesStore.verificationMode,
                        statusMessage = pendingTag?.let { tag ->
                            "HabitVault $tag is verified and ready to install."
                        } ?: "Verified update is ready to install."
                    )
                }
                return
            } else if (savedPath != null) {
                preferencesStore.clearDownloadedApkInfo()
            }
        }

        _state.update {
            it.copy(
                installedVersionName = installedName,
                installedVersionCode = installedCode,
                lastCheckEpochMillis = preferencesStore.lastCheckEpochMillis,
                justUpgradedToVersion = upgradedTo,
                statusMessage = upgradedTo?.let { tag -> "Updated to $tag." }
            )
        }
    }

    suspend fun checkIfDue(
        autoDownload: Boolean = true,
        showNotification: Boolean = true
    ): ReleaseCheckResult? {
        val elapsed = nowMillis() - preferencesStore.lastCheckEpochMillis
        if (preferencesStore.lastCheckEpochMillis > 0L && elapsed < UpdateConstants.FOREGROUND_CHECK_THROTTLE_MILLIS) {
            return null
        }
        return checkForUpdates(isManual = false, showNotification = showNotification, autoDownload = autoDownload)
    }

    suspend fun checkForUpdates(
        isManual: Boolean,
        showNotification: Boolean = false,
        autoDownload: Boolean = false
    ): ReleaseCheckResult {
        if (!checkMutex.tryLock()) {
            return ReleaseCheckResult.NoInstallableRelease("Update check already in progress.")
        }
        try {
            val (installedName, installedCode) = installedVersionProvider()
            _state.update {
                it.copy(
                    installedVersionName = installedName,
                    installedVersionCode = installedCode,
                    status = UpdateStatus.CHECKING,
                    errorMessage = null,
                    statusMessage = if (isManual) "Checking GitHub releases…" else it.statusMessage
                )
            }

            val result = withContext(Dispatchers.IO) {
                releaseClient.fetchLatestRelease(installedName)
            }

            when (result) {
                is ReleaseCheckResult.UpdateAvailable -> {
                    val checkedAt = nowMillis()
                    preferencesStore.lastCheckEpochMillis = checkedAt
                    val release = result.release
                    val releaseVersionCode = release.version.toVersionCode()
                    if (installedCode > 1L && releaseVersionCode <= installedCode) {
                        cleanupAllUpdateFiles()
                        preferencesStore.clearDownloadedApkInfo()
                        preferencesStore.clearUpdatePromptState()
                        cancelUpdateNotification()
                        _state.update {
                            it.copy(
                                status = UpdateStatus.UP_TO_DATE,
                                availableRelease = null,
                                isPromptDismissed = false,
                                lastCheckEpochMillis = checkedAt,
                                errorMessage = null,
                                statusMessage = "You're on the latest version (v$installedName)."
                            )
                        }
                        return ReleaseCheckResult.UpToDate(release.tagName)
                    }

                    val isSameDismissedTag = preferencesStore.dismissedTagName == release.tagName
                    val cooldownExpired = checkedAt - preferencesStore.dismissedAtEpochMillis >= UpdateConstants.REMINDER_COOLDOWN_MILLIS
                    val isDismissed = !isManual && isSameDismissedTag && !cooldownExpired
                    if (isManual || (isSameDismissedTag && cooldownExpired)) {
                        preferencesStore.dismissedTagName = null
                        preferencesStore.dismissedAtEpochMillis = 0L
                        if (isSameDismissedTag && cooldownExpired && preferencesStore.lastNotifiedTagName == release.tagName) {
                            preferencesStore.lastNotifiedTagName = null
                        }
                    }

                    // Keep READY_TO_INSTALL state if this exact release is already downloaded and verified.
                    val alreadyReady = preferencesStore.downloadedTagName == release.tagName &&
                        preferencesStore.downloadedApkPath?.let(::File)?.isFile == true

                    _state.update {
                        it.copy(
                            status = if (alreadyReady) UpdateStatus.READY_TO_INSTALL else UpdateStatus.UPDATE_AVAILABLE,
                            availableRelease = release,
                            isPromptDismissed = isDismissed,
                            lastCheckEpochMillis = checkedAt,
                            downloadedApkPath = if (alreadyReady) preferencesStore.downloadedApkPath else null,
                            downloadedVersionName = if (alreadyReady) preferencesStore.downloadedVersionName else null,
                            verificationMode = if (alreadyReady) preferencesStore.verificationMode else null,
                            errorMessage = null,
                            statusMessage = if (alreadyReady) {
                                "HabitVault ${release.tagName} is verified and ready to install."
                            } else {
                                "HabitVault ${release.tagName} is available."
                            }
                        )
                    }

                    if (showNotification && !isDismissed && preferencesStore.lastNotifiedTagName != release.tagName) {
                        if (notifyNewRelease(release)) {
                            preferencesStore.lastNotifiedTagName = release.tagName
                        }
                    }

                    if (autoDownload && !isDismissed && !alreadyReady) {
                        workScheduler.enqueueDownload(release, replaceExisting = false)
                    }
                }

                is ReleaseCheckResult.UpToDate -> {
                    val checkedAt = nowMillis()
                    preferencesStore.lastCheckEpochMillis = checkedAt
                    cleanupAllUpdateFiles()
                    preferencesStore.clearDownloadedApkInfo()
                    preferencesStore.clearUpdatePromptState()
                    cancelUpdateNotification()
                    _state.update {
                        it.copy(
                            status = UpdateStatus.UP_TO_DATE,
                            availableRelease = null,
                            isPromptDismissed = false,
                            downloadedApkPath = null,
                            downloadedVersionName = null,
                            verificationMode = null,
                            lastCheckEpochMillis = checkedAt,
                            errorMessage = null,
                            statusMessage = "You're on the latest version (v$installedName)."
                        )
                    }
                }

                is ReleaseCheckResult.NoInstallableRelease -> {
                    val checkedAt = nowMillis()
                    preferencesStore.lastCheckEpochMillis = checkedAt
                    _state.update {
                        it.copy(
                            status = UpdateStatus.UP_TO_DATE,
                            availableRelease = null,
                            lastCheckEpochMillis = checkedAt,
                            errorMessage = null,
                            statusMessage = result.reason
                        )
                    }
                }

                is ReleaseCheckResult.RateLimited -> {
                    val hint = result.retryAfterSeconds?.let { " Retry after ${it}s." }.orEmpty()
                    _state.update {
                        it.copy(
                            status = UpdateStatus.ERROR,
                            errorMessage = "GitHub API rate limit reached.$hint",
                            statusMessage = null
                        )
                    }
                }

                is ReleaseCheckResult.Failure -> {
                    if (result.isTransient) {
                        workScheduler.enqueueCheckWhenConnected()
                    }
                    _state.update {
                        it.copy(
                            status = if (isManual) UpdateStatus.ERROR else it.status.takeUnless { s -> s == UpdateStatus.CHECKING } ?: UpdateStatus.IDLE,
                            errorMessage = if (isManual) result.message else it.errorMessage,
                            statusMessage = if (isManual) null else it.statusMessage
                        )
                    }
                }
            }
            return result
        } finally {
            checkMutex.unlock()
        }
    }

    fun dismissAvailableUpdate() {
        val tag = _state.value.availableRelease?.tagName ?: return
        preferencesStore.dismissedTagName = tag
        preferencesStore.dismissedAtEpochMillis = nowMillis()
        cancelUpdateNotification()
        _state.update {
            it.copy(
                isPromptDismissed = true,
                statusMessage = "Update reminder snoozed for $tag."
            )
        }
    }

    fun startDownload() {
        val release = _state.value.availableRelease ?: return
        val existingPath = preferencesStore.downloadedApkPath
        val existingFile = existingPath?.let(::File)
        if (preferencesStore.downloadedTagName == release.tagName &&
            existingFile != null &&
            existingFile.isFile &&
            existingFile.length() == release.apkAsset.sizeBytes
        ) {
            _state.update {
                it.copy(
                    status = UpdateStatus.READY_TO_INSTALL,
                    downloadedApkPath = existingFile.absolutePath,
                    downloadedVersionName = preferencesStore.downloadedVersionName ?: release.tagName,
                    verificationMode = preferencesStore.verificationMode,
                    errorMessage = null,
                    statusMessage = "HabitVault ${release.tagName} is already verified and ready to install."
                )
            }
            return
        }

        val replaceExisting = _state.value.status == UpdateStatus.ERROR
        _state.update {
            it.copy(
                status = UpdateStatus.DOWNLOADING,
                downloadProgressPercent = 0,
                errorMessage = null,
                statusMessage = "Starting download for ${release.tagName}…"
            )
        }
        workScheduler.enqueueDownload(release, replaceExisting = replaceExisting)
    }

    suspend fun performDownloadAndVerify(
        tagName: String,
        asset: GitHubReleaseAsset,
        onProgress: (Int) -> Unit = {},
        willRetryOnTransientError: Boolean = false
    ): DownloadWorkOutcome {
        if (!downloadMutex.tryLock()) {
            return DownloadWorkOutcome.TransientFailure("Another update download is already in progress.")
        }
        try {
            // Avoid downloading the exact same verified version repeatedly.
            val existingFile = preferencesStore.downloadedApkPath?.let(::File)
            if (preferencesStore.downloadedTagName == tagName &&
                existingFile != null &&
                existingFile.isFile &&
                (asset.sizeBytes <= 0L || existingFile.length() == asset.sizeBytes)
            ) {
                _state.update {
                    it.copy(
                        status = UpdateStatus.READY_TO_INSTALL,
                        downloadedApkPath = existingFile.absolutePath,
                        downloadedVersionName = preferencesStore.downloadedVersionName ?: tagName,
                        verificationMode = preferencesStore.verificationMode,
                        errorMessage = null,
                        statusMessage = "Verified and ready to install."
                    )
                }
                return DownloadWorkOutcome.ReadyToInstall(existingFile)
            }

            cleanupOldUpdateFiles(keepFileName = null)
            preferencesStore.clearDownloadedApkInfo()

            _state.update {
                it.copy(
                    status = UpdateStatus.DOWNLOADING,
                    downloadProgressPercent = 0,
                    errorMessage = null,
                    statusMessage = "Downloading $tagName…"
                )
            }

            val downloadResult = withContext(Dispatchers.IO) {
                releaseClient.downloadApk(
                    asset = asset,
                    destinationDir = updatesDir,
                    onProgress = { percent ->
                        _state.update { state ->
                            state.copy(
                                status = UpdateStatus.DOWNLOADING,
                                downloadProgressPercent = percent
                            )
                        }
                        onProgress(percent)
                    }
                )
            }

            val downloadedFile = when (downloadResult) {
                is DownloadOutcome.Success -> downloadResult.file
                is DownloadOutcome.Failure -> {
                    _state.update {
                        it.copy(
                            status = if (downloadResult.isTransient && willRetryOnTransientError) {
                                UpdateStatus.DOWNLOADING
                            } else {
                                UpdateStatus.ERROR
                            },
                            errorMessage = downloadResult.message,
                            statusMessage = if (downloadResult.isTransient && willRetryOnTransientError) {
                                "Download interrupted. Retrying…"
                            } else {
                                null
                            }
                        )
                    }
                    return if (downloadResult.isTransient) {
                        DownloadWorkOutcome.TransientFailure(downloadResult.message)
                    } else {
                        DownloadWorkOutcome.PermanentFailure(downloadResult.message)
                    }
                }
            }

            _state.update {
                it.copy(
                    status = UpdateStatus.VERIFYING,
                    downloadProgressPercent = 100,
                    statusMessage = "Verifying APK integrity and signature…"
                )
            }

            val (_, installedCode) = installedVersionProvider()
            val verification = withContext(Dispatchers.IO) {
                apkVerifier.verify(
                    apkFile = downloadedFile,
                    expectedAsset = asset,
                    installedVersionCode = installedCode
                )
            }

            return when (verification) {
                is ApkVerificationResult.Verified -> {
                    preferencesStore.downloadedApkPath = verification.file.absolutePath
                    preferencesStore.downloadedTagName = tagName
                    preferencesStore.downloadedVersionName = verification.apkVersionName ?: tagName
                    preferencesStore.verificationMode = verification.integrityMode

                    _state.update {
                        it.copy(
                            status = UpdateStatus.READY_TO_INSTALL,
                            downloadedApkPath = verification.file.absolutePath,
                            downloadedVersionName = verification.apkVersionName ?: tagName,
                            verificationMode = verification.integrityMode,
                            errorMessage = null,
                            statusMessage = "Verified and ready to install."
                        )
                    }
                    if (preferencesStore.dismissedTagName != tagName) {
                        notifyReadyToInstall(tagName)
                    }
                    DownloadWorkOutcome.ReadyToInstall(verification.file)
                }

                is ApkVerificationResult.Rejected -> {
                    if (downloadedFile.exists()) downloadedFile.delete()
                    preferencesStore.clearDownloadedApkInfo()
                    _state.update {
                        it.copy(
                            status = UpdateStatus.ERROR,
                            downloadedApkPath = null,
                            downloadedVersionName = null,
                            verificationMode = null,
                            errorMessage = verification.reason,
                            statusMessage = null
                        )
                    }
                    DownloadWorkOutcome.PermanentFailure(verification.reason)
                }
            }
        } finally {
            downloadMutex.unlock()
        }
    }

    fun markAwaitingInstallPermission() {
        preferencesStore.pendingInstallAfterPermission = true
    }

    fun onReturnedFromInstallPermissionSettings(canInstallNow: Boolean) {
        if (!preferencesStore.pendingInstallAfterPermission) return
        preferencesStore.pendingInstallAfterPermission = false
        if (canInstallNow && _state.value.downloadedApkPath != null) {
            _state.update {
                it.copy(
                    status = UpdateStatus.READY_TO_INSTALL,
                    errorMessage = null,
                    statusMessage = "Install permission granted. Tap Install update to continue."
                )
            }
        }
    }

    fun markInstallLaunched() {
        val tag = preferencesStore.downloadedTagName ?: _state.value.availableRelease?.tagName
        preferencesStore.pendingInstallTagName = tag
        _state.update {
            it.copy(
                status = UpdateStatus.INSTALLING,
                errorMessage = null,
                statusMessage = "Confirm installation in the Android installer."
            )
        }
    }

    fun handleInstallCancelled() {
        _state.update {
            it.copy(
                status = UpdateStatus.INSTALL_CANCELLED,
                errorMessage = null,
                statusMessage = "Installation cancelled. Tap Install update whenever you're ready."
            )
        }
    }

    fun handleInstallLaunchFailed(message: String) {
        _state.update {
            it.copy(
                status = UpdateStatus.ERROR,
                errorMessage = message,
                statusMessage = null
            )
        }
    }

    fun cleanupOldUpdateFiles(keepFileName: String? = null) {
        if (!updatesDir.isDirectory) return
        updatesDir.listFiles()?.forEach { file ->
            if (file.name != keepFileName) {
                file.delete()
            }
        }
    }

    private fun cleanupAllUpdateFiles() {
        cleanupOldUpdateFiles(keepFileName = null)
    }

    companion object {
        fun readInstalledVersion(context: Context): Pair<String, Long> {
            return try {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                (info.versionName ?: "0.1.0-dev") to code
            } catch (_: Exception) {
                "0.1.0-dev" to 1L
            }
        }
    }
}
