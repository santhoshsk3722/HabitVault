package com.habitvault.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.habitvault.app.core.di.AppContainer
import com.habitvault.app.data.detection.DetectionPermissionsHelper
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.update.ApkInstallerHelper
import com.habitvault.app.data.update.UpdateNotificationHelper
import com.habitvault.app.presentation.navigation.HabitVaultNavHost
import com.habitvault.app.presentation.theme.HabitVaultTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer
    private var lastExactAlarmAllowed: Boolean = false
    private val openSettingsRequest = mutableStateOf(false)
    private val openMoneyPendingRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appContainer = (application as HabitVaultApplication).container
        lastExactAlarmAllowed = AndroidHabitReminderScheduler.canScheduleExactAlarms(this)
        openSettingsRequest.value = intent?.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_SETTINGS, false) == true
        openMoneyPendingRequest.value = intent?.getBooleanExtra(DetectionPermissionsHelper.EXTRA_OPEN_MONEY_PENDING, false) == true

        setContent {
            val appearancePrefs by appContainer.appearancePreferencesStore.preferences.collectAsStateWithLifecycle()
            HabitVaultTheme(appearancePreferences = appearancePrefs) {
                HabitVaultNavHost(
                    appContainer = appContainer,
                    openSettingsRequested = openSettingsRequest.value,
                    onOpenSettingsHandled = { openSettingsRequest.value = false },
                    openMoneyPendingRequested = openMoneyPendingRequest.value,
                    onOpenMoneyPendingHandled = { openMoneyPendingRequest.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(UpdateNotificationHelper.EXTRA_OPEN_SETTINGS, false)) {
            openSettingsRequest.value = true
        }
        if (intent.getBooleanExtra(DetectionPermissionsHelper.EXTRA_OPEN_MONEY_PENDING, false)) {
            openMoneyPendingRequest.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        appContainer.currentDateProvider.refreshNow()

        val exactAllowedNow = AndroidHabitReminderScheduler.canScheduleExactAlarms(this)
        if (exactAllowedNow && !lastExactAlarmAllowed) {
            lifecycleScope.launch(Dispatchers.IO) {
                val activeHabits = appContainer.habitRepository.getActiveHabitsSnapshot()
                appContainer.reminderScheduler.rescheduleAll(activeHabits)
            }
        }
        lastExactAlarmAllowed = exactAllowedNow

        appContainer.appUpdateManager.onReturnedFromInstallPermissionSettings(
            ApkInstallerHelper.canRequestPackageInstalls(this)
        )
        lifecycleScope.launch(Dispatchers.IO) {
            appContainer.appUpdateManager.checkIfDue(autoDownload = true)
            appContainer.financeRepository.processDueRecurringRules(
                appContainer.currentDateProvider.currentDate.value
            )
        }
    }
}
