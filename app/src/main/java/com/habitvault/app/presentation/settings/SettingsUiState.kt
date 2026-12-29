package com.habitvault.app.presentation.settings

import com.habitvault.app.domain.backup.BackupPayload

data class SettingsUiState(
    val isBusy: Boolean = false,
    val pendingRestorePayload: BackupPayload? = null,
    val feedbackMessage: String? = null
)
