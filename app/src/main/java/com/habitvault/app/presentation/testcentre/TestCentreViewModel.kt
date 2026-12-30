package com.habitvault.app.presentation.testcentre

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.data.testcentre.DeviceValidationStore
import com.habitvault.app.data.testcentre.DiagnosticReportExporter
import com.habitvault.app.data.testcentre.TestCentreEngine
import com.habitvault.app.data.update.AppUpdateManager
import com.habitvault.app.domain.testcentre.DeviceValidationCheck
import com.habitvault.app.domain.testcentre.TestCentreCategory
import com.habitvault.app.domain.testcentre.TestCentreResult
import com.habitvault.app.domain.testcentre.TestCentreStatus
import com.habitvault.app.domain.testcentre.TestCentreSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TestCentreTab(val label: String) {
    AUTOMATED("Automated"),
    DEVICE_VALIDATION("Device Validation")
}

data class TestCentreUiState(
    val selectedTab: TestCentreTab = TestCentreTab.AUTOMATED,
    val selectedCategory: TestCentreCategory? = null,
    val isRunning: Boolean = false,
    val currentRunningName: String? = null,
    val progressFraction: Float = 0f,
    val results: List<TestCentreResult> = emptyList(),
    val summary: TestCentreSummary = TestCentreSummary(),
    val deviceChecks: List<DeviceValidationCheck> = emptyList(),
    val feedbackMessage: String? = null
)

class TestCentreViewModel(
    private val engine: TestCentreEngine,
    private val deviceValidationStore: DeviceValidationStore
) : ViewModel() {

    private var runJob: Job? = null
    private val _uiState = MutableStateFlow(
        run {
            val initial = engine.initialResults()
            TestCentreUiState(
                results = initial,
                summary = engine.summarize(initial),
                deviceChecks = deviceValidationStore.readAll()
            )
        }
    )
    val uiState: StateFlow<TestCentreUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            deviceValidationStore.checks.collect { checks ->
                _uiState.update { it.copy(deviceChecks = checks) }
            }
        }
    }

    fun selectTab(tab: TestCentreTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectCategory(category: TestCentreCategory?) {
        _uiState.update { it.copy(selectedCategory = if (it.selectedCategory == category) null else category) }
    }

    fun runAll() {
        executeList(engine.catalog.map { it.id })
    }

    fun runSingle(id: String) {
        executeList(listOf(id))
    }

    fun rerunFailed() {
        val failedIds = _uiState.value.results
            .filter { it.status == TestCentreStatus.FAIL || it.status == TestCentreStatus.BLOCKED }
            .map { it.id }
        if (failedIds.isEmpty()) {
            _uiState.update { it.copy(feedbackMessage = "No failed or blocked tests to rerun.") }
            return
        }
        executeList(failedIds)
    }

    private fun executeList(targetIds: List<String>) {
        if (_uiState.value.isRunning) return
        val targets = engine.catalog.filter { it.id in targetIds }
        if (targets.isEmpty()) return

        runJob = viewModelScope.launch {
            _uiState.update { it.copy(isRunning = true, progressFraction = 0f, currentRunningName = targets.first().name) }
            try {
                targets.forEachIndexed { idx, tc ->
                    _uiState.update {
                        it.copy(
                            currentRunningName = tc.name,
                            progressFraction = idx.toFloat() / targets.size.toFloat()
                        )
                    }
                    val result = engine.runCase(tc)
                    _uiState.update { state ->
                        val updated = state.results.map { if (it.id == result.id) result else it }
                        state.copy(
                            results = updated,
                            summary = engine.summarize(updated),
                            progressFraction = (idx + 1).toFloat() / targets.size.toFloat()
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(feedbackMessage = "Test run cancelled.") }
            } finally {
                _uiState.update { it.copy(isRunning = false, currentRunningName = null) }
            }
        }
    }

    fun cancelRun() {
        runJob?.cancel()
        runJob = null
    }

    fun updateDeviceCheckStatus(id: String, status: TestCentreStatus, note: String = "") {
        deviceValidationStore.updateStatus(id, status, note)
    }

    fun resetDeviceChecks() {
        deviceValidationStore.resetAll()
        _uiState.update { it.copy(feedbackMessage = "Device validation checklist reset to NOT RUN.") }
    }

    fun exportDiagnosticReport(context: Context, uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val (vName, vCode) = AppUpdateManager.readInstalledVersion(context)
                    val state = _uiState.value
                    val text = DiagnosticReportExporter.buildTextReport(
                        appVersionName = vName,
                        appVersionCode = vCode,
                        summary = state.summary,
                        results = state.results,
                        deviceChecks = state.deviceChecks
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Unable to open destination file.")
                }
            }
            _uiState.update {
                it.copy(
                    feedbackMessage = result.fold(
                        onSuccess = { "Privacy-safe diagnostic report exported." },
                        onFailure = { err -> "Export failed: ${err.message}" }
                    )
                )
            }
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    class Factory(
        private val engine: TestCentreEngine,
        private val deviceValidationStore: DeviceValidationStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TestCentreViewModel::class.java)) {
                return TestCentreViewModel(engine, deviceValidationStore) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
