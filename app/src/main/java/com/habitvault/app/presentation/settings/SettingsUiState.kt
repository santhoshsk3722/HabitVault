package com.habitvault.app.presentation.settings

import com.habitvault.app.data.demo.DemoDataStatus
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.update.AppUpdateState

data class SettingsUiState(
    val isBusy: Boolean = false,
    val pendingRestorePayload: BackupPayload? = null,
    val feedbackMessage: String? = null,
    val updateState: AppUpdateState = AppUpdateState(),
    val demoStatus: DemoDataStatus = DemoDataStatus(),
    val isDemoBusy: Boolean = false
)
