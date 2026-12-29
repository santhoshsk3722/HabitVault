package com.habitvault.app.data.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.domain.update.GitHubReleaseAsset
import com.habitvault.app.domain.update.UpdateConstants

class UpdateDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HabitVaultApplication ?: return Result.failure()
        val tagName = inputData.getString(WorkManagerUpdateScheduler.KEY_TAG_NAME)?.trim()
            .takeUnless { it.isNullOrEmpty() } ?: return Result.failure()
        val assetName = inputData.getString(WorkManagerUpdateScheduler.KEY_ASSET_NAME)?.trim()
            .takeUnless { it.isNullOrEmpty() } ?: return Result.failure()
        val downloadUrl = inputData.getString(WorkManagerUpdateScheduler.KEY_DOWNLOAD_URL)?.trim()
            .takeUnless { it.isNullOrEmpty() } ?: return Result.failure()
        val assetSize = inputData.getLong(WorkManagerUpdateScheduler.KEY_ASSET_SIZE, 0L)
        val assetDigest = inputData.getString(WorkManagerUpdateScheduler.KEY_ASSET_DIGEST)

        val asset = GitHubReleaseAsset(
            name = assetName,
            downloadUrl = downloadUrl,
            sizeBytes = assetSize,
            sha256Digest = assetDigest
        )

        val canRetry = runAttemptCount < UpdateConstants.MAX_DOWNLOAD_RETRIES
        var lastNotifiedBucket = -1
        val outcome = app.container.appUpdateManager.performDownloadAndVerify(
            tagName = tagName,
            asset = asset,
            onProgress = { percent ->
                setProgressAsync(workDataOf(KEY_PROGRESS_PERCENT to percent))
                val bucket = percent / 10
                if (bucket != lastNotifiedBucket && percent < 100) {
                    lastNotifiedBucket = bucket
                    UpdateNotificationHelper.showDownloadProgressNotification(
                        applicationContext,
                        tagName,
                        percent
                    )
                }
            },
            willRetryOnTransientError = canRetry
        )

        return when (outcome) {
            is DownloadWorkOutcome.ReadyToInstall -> {
                UpdateNotificationHelper.cancelProgressNotification(applicationContext)
                Result.success()
            }
            is DownloadWorkOutcome.TransientFailure -> {
                UpdateNotificationHelper.cancelProgressNotification(applicationContext)
                if (canRetry) Result.retry() else Result.failure()
            }
            is DownloadWorkOutcome.PermanentFailure -> {
                UpdateNotificationHelper.cancelProgressNotification(applicationContext)
                Result.failure()
            }
        }
    }

    companion object {
        const val KEY_PROGRESS_PERCENT = "progress_percent"
    }
}
