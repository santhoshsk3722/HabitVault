package com.habitvault.app.presentation.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.data.backup.LocalBackupManager
import com.habitvault.app.data.demo.DemoDataManager
import com.habitvault.app.data.update.AppUpdateManager
import com.habitvault.app.domain.backup.BackupParseResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val backupManager: LocalBackupManager,
    private val appUpdateManager: AppUpdateManager? = null,
    private val demoDataManager: DemoDataManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            updateState = appUpdateManager?.state?.value ?: SettingsUiState().updateState
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        if (appUpdateManager != null) {
            viewModelScope.launch {
                appUpdateManager.state.collect { updateState ->
                    _uiState.update { it.copy(updateState = updateState) }
                }
            }
        }
        refreshDemoStatus()
    }

    fun refreshDemoStatus() {
        val manager = demoDataManager ?: return
        viewModelScope.launch {
            val status = manager.getStatus()
            _uiState.update { it.copy(demoStatus = status) }
        }
    }

    fun loadDemoData() {
        val manager = demoDataManager ?: return
        if (_uiState.value.isDemoBusy) return
        _uiState.update { it.copy(isDemoBusy = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                val res = manager.loadDemoData()
                _uiState.update { it.copy(isDemoBusy = false, demoStatus = res.status, feedbackMessage = res.message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isDemoBusy = false, feedbackMessage = "Demo load failed: ${e.message}") }
            }
        }
    }

    fun resetDemoData() {
        val manager = demoDataManager ?: return
        if (_uiState.value.isDemoBusy) return
        _uiState.update { it.copy(isDemoBusy = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                val res = manager.resetDemoData()
                _uiState.update { it.copy(isDemoBusy = false, demoStatus = res.status, feedbackMessage = res.message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isDemoBusy = false, feedbackMessage = "Demo reset failed: ${e.message}") }
            }
        }
    }

    fun removeDemoData() {
        val manager = demoDataManager ?: return
        if (_uiState.value.isDemoBusy) return
        _uiState.update { it.copy(isDemoBusy = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                val res = manager.removeDemoData()
                _uiState.update { it.copy(isDemoBusy = false, demoStatus = res.status, feedbackMessage = res.message) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isDemoBusy = false, feedbackMessage = "Demo removal failed: ${e.message}") }
            }
        }
    }

    fun suggestedBackupFileName(): String = backupManager.suggestedBackupFileName()

    fun checkForUpdates() {
        val manager = appUpdateManager ?: return
        viewModelScope.launch {
            manager.checkForUpdates(isManual = true, showNotification = false)
        }
    }

    fun downloadUpdate() {
        appUpdateManager?.startDownload()
    }

    fun remindLaterForUpdate() {
        appUpdateManager?.dismissAvailableUpdate()
    }

    fun markAwaitingInstallPermission() {
        appUpdateManager?.markAwaitingInstallPermission()
    }

    fun markInstallLaunched() {
        appUpdateManager?.markInstallLaunched()
    }

    fun handleInstallCancelled() {
        appUpdateManager?.handleInstallCancelled()
    }

    fun handleInstallLaunchFailed(message: String) {
        appUpdateManager?.handleInstallLaunchFailed(message)
    }

    fun exportBackup(uri: Uri) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                val summary = backupManager.exportToUri(uri)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        feedbackMessage = "Backup exported: ${summary.habitCount} habit(s), " +
                            "${summary.categoryCount} category(ies), ${summary.completionLogCount} log(s)."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        feedbackMessage = "Export failed: ${e.message ?: "Unable to write file."}"
                    )
                }
            }
        }
    }

    fun inspectBackupForRestore(uri: Uri) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, feedbackMessage = null) }
        viewModelScope.launch {
            when (val result = backupManager.readAndValidateFromUri(uri)) {
                is BackupParseResult.Success -> {
                    _uiState.update {
                        it.copy(isBusy = false, pendingRestorePayload = result.payload)
                    }
                }
                is BackupParseResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingRestorePayload = null,
                            feedbackMessage = "Invalid backup: ${result.errorMessage}"
                        )
                    }
                }
            }
        }
    }

    fun dismissRestoreDialog() {
        _uiState.update { it.copy(pendingRestorePayload = null) }
    }

    fun confirmRestore() {
        val payload = _uiState.value.pendingRestorePayload ?: return
        _uiState.update { it.copy(pendingRestorePayload = null, isBusy = true, feedbackMessage = null) }
        viewModelScope.launch {
            try {
                val summary = backupManager.restoreBackup(payload)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        feedbackMessage = "Backup restored: ${summary.habitCount} habit(s), " +
                            "${summary.categoryCount} category(ies), ${summary.completionLogCount} log(s)."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        feedbackMessage = "Restore failed: ${e.message ?: "Existing data was preserved."}"
                    )
                }
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    class Factory(
        private val backupManager: LocalBackupManager,
        private val appUpdateManager: AppUpdateManager? = null,
        private val demoDataManager: DemoDataManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                return SettingsViewModel(backupManager, appUpdateManager, demoDataManager) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
