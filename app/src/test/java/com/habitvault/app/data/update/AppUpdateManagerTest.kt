package com.habitvault.app.data.update

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.domain.update.ApkUpdateVerifier
import com.habitvault.app.domain.update.ApkVerificationResult
import com.habitvault.app.domain.update.GitHubRelease
import com.habitvault.app.domain.update.GitHubReleaseAsset
import com.habitvault.app.domain.update.ReleaseCheckResult
import com.habitvault.app.domain.update.SemanticVersion
import com.habitvault.app.domain.update.UpdateConstants
import com.habitvault.app.domain.update.UpdateStatus
import com.habitvault.app.domain.update.VerificationIntegrityMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private class FakeReleaseApiClient(
    var checkHandler: (String) -> ReleaseCheckResult = { ReleaseCheckResult.UpToDate("v0.25") },
    var downloadHandler: (GitHubReleaseAsset, File, (Int) -> Unit) -> DownloadOutcome = { asset, dir, onProgress ->
        dir.mkdirs()
        val f = File(dir, asset.name)
        f.writeBytes(ByteArray(64) { 1 })
        onProgress(50)
        onProgress(100)
        DownloadOutcome.Success(f)
    }
) : ReleaseApiClient {
    val checkCalls = AtomicInteger(0)

    override fun fetchLatestRelease(installedVersionName: String): ReleaseCheckResult {
        checkCalls.incrementAndGet()
        return checkHandler(installedVersionName)
    }

    override fun downloadApk(
        asset: GitHubReleaseAsset,
        destinationDir: File,
        onProgress: (Int) -> Unit
    ): DownloadOutcome = downloadHandler(asset, destinationDir, onProgress)
}

private class FakeApkVerifier(
    var handler: (File, GitHubReleaseAsset, Long) -> ApkVerificationResult = { file, _, _ ->
        ApkVerificationResult.Verified(
            file = file,
            apkVersionCode = 26_000L,
            apkVersionName = "0.26",
            fileSha256 = "a".repeat(64),
            integrityMode = VerificationIntegrityMode.DIGEST_AND_SIGNATURE
        )
    }
) : ApkUpdateVerifier {
    override fun verify(
        apkFile: File,
        expectedAsset: GitHubReleaseAsset,
        installedVersionCode: Long
    ): ApkVerificationResult = handler(apkFile, expectedAsset, installedVersionCode)
}

private class FakeUpdateWorkScheduler : UpdateWorkScheduler {
    val periodicCount = AtomicInteger(0)
    val connectivityCheckCount = AtomicInteger(0)
    val downloadCount = AtomicInteger(0)

    override fun schedulePeriodicCheck() {
        periodicCount.incrementAndGet()
    }

    override fun enqueueCheckWhenConnected() {
        connectivityCheckCount.incrementAndGet()
    }

    override fun enqueueDownload(release: GitHubRelease, replaceExisting: Boolean) {
        downloadCount.incrementAndGet()
    }

    override fun cancelDownload() = Unit
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppUpdateManagerTest {

    private lateinit var context: Context
    private lateinit var updatesDir: File
    private lateinit var prefsStore: UpdatePreferencesStore
    private lateinit var client: FakeReleaseApiClient
    private lateinit var verifier: FakeApkVerifier
    private lateinit var scheduler: FakeUpdateWorkScheduler
    private var installedVersion: Pair<String, Long> = "0.25" to 25_000L
    private var nowEpochMillis: Long = 1_000_000L
    private var notificationsShown = 0
    private var readyNotificationsShown = 0
    private var cancelledNotifications = 0

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        updatesDir = File(context.cacheDir, "updates_test_${System.nanoTime()}").apply { mkdirs() }
        prefsStore = UpdatePreferencesStore(context)
        prefsStore.clearDownloadedApkInfo()
        prefsStore.clearUpdatePromptState()
        prefsStore.lastCheckEpochMillis = 0L
        client = FakeReleaseApiClient()
        verifier = FakeApkVerifier()
        scheduler = FakeUpdateWorkScheduler()
        installedVersion = "0.25" to 25_000L
        nowEpochMillis = 1_000_000L
        notificationsShown = 0
        readyNotificationsShown = 0
        cancelledNotifications = 0
    }

    @After
    fun tearDown() {
        updatesDir.deleteRecursively()
        prefsStore.clearDownloadedApkInfo()
    }

    private fun sampleRelease(tagName: String = "v0.26", minor: Int = 26) = GitHubRelease(
        tagName = tagName,
        version = SemanticVersion(0, minor, 0),
        title = "HabitVault $tagName",
        releaseNotes = "Bug fixes",
        htmlUrl = "https://github.com/santhoshsk3722/HabitVault/releases/tag/$tagName",
        publishedAtIso = "2026-12-30T10:00:00Z",
        isPrerelease = false,
        isDraft = false,
        apkAsset = GitHubReleaseAsset(
            name = "HabitVault-$tagName.apk",
            downloadUrl = "https://github.com/santhoshsk3722/HabitVault/releases/download/$tagName/HabitVault-$tagName.apk",
            sizeBytes = 64L,
            sha256Digest = "a".repeat(64)
        )
    )

    private fun createManager() = AppUpdateManager(
        context = context,
        releaseClient = client,
        apkVerifier = verifier,
        workScheduler = scheduler,
        preferencesStore = prefsStore,
        updatesDir = updatesDir,
        nowMillis = { nowEpochMillis },
        installedVersionProvider = { installedVersion },
        notifyNewRelease = {
            notificationsShown++
            true
        },
        notifyReadyToInstall = {
            readyNotificationsShown++
            true
        },
        cancelUpdateNotification = {
            cancelledNotifications++
        }
    )

    @Test
    fun manifestDeclaresInternetInstallPackagesAndScopedFileProvider() {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val permissions = packageInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(Manifest.permission.INTERNET in permissions)
        assertTrue(Manifest.permission.REQUEST_INSTALL_PACKAGES in permissions)

        val provider = context.packageManager.resolveContentProvider("${context.packageName}.fileprovider", 0)
        assertNotNull(provider)
        assertFalse(provider!!.exported)
        assertTrue(provider.grantUriPermissions)
    }

    @Test
    fun handlesRateLimitingAndNoUpdateScenarios() = runTest {
        val manager = createManager()
        client.checkHandler = { ReleaseCheckResult.RateLimited(retryAfterSeconds = 60) }

        val rateResult = manager.checkForUpdates(isManual = true)
        assertTrue(rateResult is ReleaseCheckResult.RateLimited)
        assertEquals(UpdateStatus.ERROR, manager.state.value.status)
        assertTrue(manager.state.value.errorMessage!!.contains("rate limit"))
        assertEquals(0L, prefsStore.lastCheckEpochMillis)

        client.checkHandler = { ReleaseCheckResult.UpToDate("v0.25") }
        val upToDateResult = manager.checkForUpdates(isManual = true)
        assertTrue(upToDateResult is ReleaseCheckResult.UpToDate)
        assertEquals(UpdateStatus.UP_TO_DATE, manager.state.value.status)
        assertEquals(nowEpochMillis, prefsStore.lastCheckEpochMillis)
    }

    @Test
    fun preventsDuplicateSimultaneousChecksAndRespectsDismissalUntilManualOrNewTag() = runTest {
        val release26 = sampleRelease("v0.26", 26)
        val enteredFirstCheck = CountDownLatch(1)
        val releaseFirstCheck = CountDownLatch(1)
        client.checkHandler = {
            enteredFirstCheck.countDown()
            releaseFirstCheck.await(5, TimeUnit.SECONDS)
            ReleaseCheckResult.UpdateAvailable(release26)
        }
        val manager = createManager()

        val firstCheck = async(Dispatchers.IO) { manager.checkForUpdates(isManual = false, showNotification = true) }
        assertTrue(enteredFirstCheck.await(5, TimeUnit.SECONDS))
        val secondCheck = manager.checkForUpdates(isManual = false, showNotification = true)
        releaseFirstCheck.countDown()
        val results = listOf(firstCheck.await(), secondCheck)
        assertEquals(1, results.count { it is ReleaseCheckResult.UpdateAvailable })
        assertEquals(1, notificationsShown)

        // Dismiss v0.26 -> background check keeps it dismissed and does not re-notify.
        manager.dismissAvailableUpdate()
        assertTrue(manager.state.value.isPromptDismissed)
        client.checkHandler = { ReleaseCheckResult.UpdateAvailable(release26) }
        manager.checkForUpdates(isManual = false, showNotification = true)
        assertTrue(manager.state.value.isPromptDismissed)
        assertEquals(1, notificationsShown)

        // Manual check clears dismissal.
        manager.checkForUpdates(isManual = true, showNotification = false)
        assertFalse(manager.state.value.isPromptDismissed)

        // Newer release v0.27 notifies again even after v0.26 was dismissed.
        manager.dismissAvailableUpdate()
        client.checkHandler = { ReleaseCheckResult.UpdateAvailable(sampleRelease("v0.27", 27)) }
        manager.checkForUpdates(isManual = false, showNotification = true)
        assertFalse(manager.state.value.isPromptDismissed)
        assertEquals(2, notificationsShown)
    }

    @Test
    fun downloadHandlesTransientRetryVerificationFailureAndCleanupOnUpgrade() = runTest {
        val manager = createManager()
        val release = sampleRelease("v0.26", 26)

        // Transient interruption signals retry while staying DOWNLOADING.
        client.downloadHandler = { _, _, _ ->
            DownloadOutcome.Failure("Connection reset", isTransient = true)
        }
        val transientOutcome = manager.performDownloadAndVerify(
            tagName = release.tagName,
            asset = release.apkAsset,
            willRetryOnTransientError = true
        )
        assertTrue(transientOutcome is DownloadWorkOutcome.TransientFailure)
        assertEquals(UpdateStatus.DOWNLOADING, manager.state.value.status)

        // Rejected signature deletes APK immediately and clears saved metadata.
        client.downloadHandler = { asset, dir, _ ->
            dir.mkdirs()
            val f = File(dir, asset.name)
            f.writeBytes(ByteArray(64) { 2 })
            DownloadOutcome.Success(f)
        }
        verifier.handler = { _, _, _ -> ApkVerificationResult.Rejected("Signature mismatch") }
        val rejectedOutcome = manager.performDownloadAndVerify(release.tagName, release.apkAsset)
        assertTrue(rejectedOutcome is DownloadWorkOutcome.PermanentFailure)
        assertEquals(UpdateStatus.ERROR, manager.state.value.status)
        assertNull(prefsStore.downloadedApkPath)
        assertEquals(0, updatesDir.listFiles()?.size ?: 0)

        // Successful download + verify transitions to READY_TO_INSTALL.
        verifier.handler = { file, _, _ ->
            ApkVerificationResult.Verified(
                file = file,
                apkVersionCode = 26_000L,
                apkVersionName = "0.26",
                fileSha256 = "a".repeat(64),
                integrityMode = VerificationIntegrityMode.DIGEST_AND_SIGNATURE
            )
        }
        val okOutcome = manager.performDownloadAndVerify(release.tagName, release.apkAsset)
        assertTrue(okOutcome is DownloadWorkOutcome.ReadyToInstall)
        assertEquals(UpdateStatus.READY_TO_INSTALL, manager.state.value.status)
        assertNotNull(prefsStore.downloadedApkPath)

        // User cancelling installation keeps verified APK ready for retry.
        manager.markInstallLaunched()
        assertEquals(UpdateStatus.INSTALLING, manager.state.value.status)
        manager.handleInstallCancelled()
        assertEquals(UpdateStatus.INSTALL_CANCELLED, manager.state.value.status)
        assertNotNull(manager.state.value.downloadedApkPath)

        // Next launch after upgrading to 0.26 cleans up temporary APK and confirms version.
        installedVersion = "0.26" to 26_000L
        manager.confirmInstalledVersionOnLaunch()
        assertEquals("v0.26", manager.state.value.justUpgradedToVersion)
        assertNull(prefsStore.downloadedApkPath)
        assertEquals(0, updatesDir.listFiles()?.size ?: 0)
    }

    @Test
    fun autoDownloadsNewReleaseSkipsDismissedAndPreventsDuplicateDownloads() = runTest {
        assertEquals(6L, UpdateConstants.PERIODIC_CHECK_HOURS)
        val manager = createManager()
        val release27 = sampleRelease("v0.27", 27)
        client.checkHandler = { ReleaseCheckResult.UpdateAvailable(release27) }

        // Background check with autoDownload = true enqueues download once.
        manager.checkForUpdates(isManual = false, showNotification = true, autoDownload = true)
        assertEquals(1, scheduler.downloadCount.get())

        // Dismiss v0.27 -> subsequent automatic check does NOT re-enqueue download or re-notify.
        manager.dismissAvailableUpdate()
        manager.checkForUpdates(isManual = false, showNotification = true, autoDownload = true)
        assertEquals(1, scheduler.downloadCount.get())
        assertEquals(1, notificationsShown)

        // Complete download and verify -> ready notification skipped while dismissed.
        val downloadCalls = AtomicInteger(0)
        client.downloadHandler = { asset, dir, _ ->
            downloadCalls.incrementAndGet()
            dir.mkdirs()
            val f = File(dir, asset.name)
            f.writeBytes(ByteArray(64) { 3 })
            DownloadOutcome.Success(f)
        }
        val firstDownload = manager.performDownloadAndVerify(release27.tagName, release27.apkAsset)
        assertTrue(firstDownload is DownloadWorkOutcome.ReadyToInstall)
        assertEquals(1, downloadCalls.get())
        assertEquals(0, readyNotificationsShown)

        // Duplicate download request for same already-verified tag is skipped completely.
        val duplicateDownload = manager.performDownloadAndVerify(release27.tagName, release27.apkAsset)
        assertTrue(duplicateDownload is DownloadWorkOutcome.ReadyToInstall)
        assertEquals(1, downloadCalls.get())

        manager.startDownload()
        assertEquals(1, scheduler.downloadCount.get())

        // UpToDate cleans up obsolete downloaded APK files.
        client.checkHandler = { ReleaseCheckResult.UpToDate("v0.27") }
        manager.checkForUpdates(isManual = true)
        assertNull(prefsStore.downloadedApkPath)
        assertEquals(0, updatesDir.listFiles()?.size ?: 0)
    }

    @Test
    fun offlineTransientCheckSchedulesConnectivityRetryAndReadyNotificationFiresWhenUndismissed() = runTest {
        val manager = createManager()
        client.checkHandler = { ReleaseCheckResult.Failure("Offline", isTransient = true) }

        val offlineResult = manager.checkForUpdates(isManual = false, autoDownload = true)
        assertTrue(offlineResult is ReleaseCheckResult.Failure)
        assertEquals(1, scheduler.connectivityCheckCount.get())
        assertEquals(0L, prefsStore.lastCheckEpochMillis)

        // Undismissed verified download notifies user that update is ready to install.
        val release27 = sampleRelease("v0.27", 27)
        val outcome = manager.performDownloadAndVerify(release27.tagName, release27.apkAsset)
        assertTrue(outcome is DownloadWorkOutcome.ReadyToInstall)
        assertEquals(1, readyNotificationsShown)
    }

    @Test
    fun notificationHelperUsesExactChannelTitleBodyAndRespectsPermission() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val shadowApp = org.robolectric.Shadows.shadowOf(app)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val shadowNm = org.robolectric.Shadows.shadowOf(notificationManager)

        // Permission denied -> returns false and posts nothing without throwing.
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val release39 = sampleRelease("v0.39", 39)
        assertFalse(UpdateNotificationHelper.showUpdateAvailableNotification(context, release39))
        assertEquals(0, shadowNm.allNotifications.size)

        // Permission granted -> channel, title, body, and PendingIntent match specification.
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(UpdateNotificationHelper.showUpdateAvailableNotification(context, release39))
        val channel = notificationManager.getNotificationChannel(UpdateNotificationHelper.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals("HabitVault App Updates", channel!!.name.toString())
        assertEquals(android.app.NotificationManager.IMPORTANCE_DEFAULT, channel.importance)

        val posted = shadowNm.allNotifications.single()
        assertEquals(
            "New version available for update!",
            posted.extras.getString(android.app.Notification.EXTRA_TITLE)
        )
        assertEquals(
            "HabitVault v0.39 is now available.\nUpdate to get the latest improvements and fixes.",
            posted.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
        )
        val shadowIntent = org.robolectric.Shadows.shadowOf(posted.contentIntent)
        assertTrue(shadowIntent.savedIntent.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_SETTINGS, false))
    }

    @Test
    fun laterDismissalRespectsCooldownVersionCodeGuardAndSuccessfulUpgradeClearsNotification() = runTest {
        val manager = createManager()
        val release26 = sampleRelease("v0.26", 26)
        client.checkHandler = { ReleaseCheckResult.UpdateAvailable(release26) }

        // Launch/foreground checkIfDue notifies once.
        manager.checkIfDue(autoDownload = false)
        assertEquals(1, notificationsShown)
        assertEquals("v0.26", prefsStore.lastNotifiedTagName)

        // Selecting Later cancels notification and suppresses re-notification within 72h.
        manager.dismissAvailableUpdate()
        assertEquals(1, cancelledNotifications)
        nowEpochMillis += UpdateConstants.FOREGROUND_CHECK_THROTTLE_MILLIS + 1_000L
        manager.checkIfDue(autoDownload = false)
        assertEquals(1, notificationsShown)

        // After 72h reminder cooldown expires, re-notifies once.
        nowEpochMillis += UpdateConstants.REMINDER_COOLDOWN_MILLIS
        manager.checkIfDue(autoDownload = false)
        assertEquals(2, notificationsShown)

        // versionCode guard rejects release if installed versionCode >= release versionCode.
        installedVersion = "0.26" to 26_000L
        nowEpochMillis += UpdateConstants.FOREGROUND_CHECK_THROTTLE_MILLIS + 1_000L
        val guarded = manager.checkIfDue(autoDownload = false)
        assertTrue(guarded is ReleaseCheckResult.UpToDate)
        assertEquals(2, notificationsShown)

        // Launching after upgrade clears previous notification and prompt state even without pendingInstallTagName.
        prefsStore.lastNotifiedTagName = "v0.26"
        manager.confirmInstalledVersionOnLaunch()
        assertNull(prefsStore.lastNotifiedTagName)
        assertTrue(cancelledNotifications >= 2)
    }
}
