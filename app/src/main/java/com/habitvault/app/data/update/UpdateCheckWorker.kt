package com.habitvault.app.data.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.habitvault.app.HabitVaultApplication
import com.habitvault.app.domain.update.ReleaseCheckResult

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HabitVaultApplication ?: return Result.failure()
        val manager = app.container.appUpdateManager
        return when (
            val result = manager.checkForUpdates(
                isManual = false,
                showNotification = true,
                autoDownload = true
            )
        ) {
            is ReleaseCheckResult.Failure -> {
                if (result.isTransient && runAttemptCount < 2) Result.retry() else Result.success()
            }
            is ReleaseCheckResult.RateLimited -> Result.success()
            else -> Result.success()
        }
    }
}
