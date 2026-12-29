package com.habitvault.app.data.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.habitvault.app.domain.update.GitHubRelease
import com.habitvault.app.domain.update.UpdateConstants
import java.util.concurrent.TimeUnit

interface UpdateWorkScheduler {
    fun schedulePeriodicCheck()
    fun enqueueCheckWhenConnected() = Unit
    fun enqueueDownload(release: GitHubRelease, replaceExisting: Boolean = false)
    fun cancelDownload()
}

class WorkManagerUpdateScheduler(
    private val context: Context
) : UpdateWorkScheduler {

    private fun workManagerOrNull(): WorkManager? = try {
        WorkManager.getInstance(context.applicationContext)
    } catch (_: IllegalStateException) {
        // Safe fallback in headless unit tests where AndroidX Startup does not run.
        null
    }

    override fun schedulePeriodicCheck() {
        val manager = workManagerOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
            UpdateConstants.PERIODIC_CHECK_HOURS,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()

        manager.enqueueUniquePeriodicWork(
            PERIODIC_CHECK_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    override fun enqueueCheckWhenConnected() {
        val manager = workManagerOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<UpdateCheckWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()

        manager.enqueueUniqueWork(
            CONNECTIVITY_CHECK_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    override fun enqueueDownload(release: GitHubRelease, replaceExisting: Boolean) {
        val manager = workManagerOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val input = workDataOf(
            KEY_TAG_NAME to release.tagName,
            KEY_ASSET_NAME to release.apkAsset.name,
            KEY_DOWNLOAD_URL to release.apkAsset.downloadUrl,
            KEY_ASSET_SIZE to release.apkAsset.sizeBytes,
            KEY_ASSET_DIGEST to release.apkAsset.sha256Digest
        )

        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(input)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        manager.enqueueUniqueWork(
            DOWNLOAD_WORK_NAME,
            policy,
            request
        )
    }

    override fun cancelDownload() {
        workManagerOrNull()?.cancelUniqueWork(DOWNLOAD_WORK_NAME)
    }

    companion object {
        const val PERIODIC_CHECK_WORK_NAME = "habitvault_periodic_update_check"
        const val CONNECTIVITY_CHECK_WORK_NAME = "habitvault_connectivity_update_check"
        const val DOWNLOAD_WORK_NAME = "habitvault_update_download"

        const val KEY_TAG_NAME = "tag_name"
        const val KEY_ASSET_NAME = "asset_name"
        const val KEY_DOWNLOAD_URL = "download_url"
        const val KEY_ASSET_SIZE = "asset_size"
        const val KEY_ASSET_DIGEST = "asset_digest"
    }
}
