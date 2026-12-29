package com.habitvault.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.habitvault.app.core.di.AppContainer
import com.habitvault.app.data.reminder.AndroidHabitReminderScheduler
import com.habitvault.app.data.update.ApkInstallerHelper
import com.habitvault.app.presentation.navigation.HabitVaultNavHost
import com.habitvault.app.presentation.theme.HabitVaultTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer
    private var lastExactAlarmAllowed: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appContainer = (application as HabitVaultApplication).container
        lastExactAlarmAllowed = AndroidHabitReminderScheduler.canScheduleExactAlarms(this)

        setContent {
            HabitVaultTheme {
                HabitVaultNavHost(
                    appContainer = appContainer
                )
            }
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
            appContainer.appUpdateManager.checkIfDue()
        }
    }
}
