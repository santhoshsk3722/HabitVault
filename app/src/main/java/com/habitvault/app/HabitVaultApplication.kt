package com.habitvault.app

import android.app.Application
import com.habitvault.app.core.di.AppContainer
import com.habitvault.app.data.reminder.HabitNotificationHelper

class HabitVaultApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        HabitNotificationHelper.ensureChannel(this)
        container.currentDateProvider.start()
        container.appUpdateManager.confirmInstalledVersionOnLaunch()
        container.updateWorkScheduler.schedulePeriodicCheck()
    }
}
