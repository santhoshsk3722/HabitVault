package com.habitvault.app.data.testcentre

import android.content.Context
import com.habitvault.app.domain.testcentre.DEFAULT_DEVICE_VALIDATION_CHECKS
import com.habitvault.app.domain.testcentre.DeviceValidationCheck
import com.habitvault.app.domain.testcentre.TestCentreStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists user-recorded physical-device validation statuses in SharedPreferences.
 * Avoids any Room schema change and NEVER auto-marks manual checks as PASS.
 */
class DeviceValidationStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _checks = MutableStateFlow(readAll())
    val checks: StateFlow<List<DeviceValidationCheck>> = _checks.asStateFlow()

    fun readAll(): List<DeviceValidationCheck> =
        DEFAULT_DEVICE_VALIDATION_CHECKS.map { template ->
            val rawStatus = prefs.getString("status_${template.id}", null)
            val status = TestCentreStatus.entries.firstOrNull { it.name == rawStatus } ?: TestCentreStatus.NOT_RUN
            val note = prefs.getString("note_${template.id}", "").orEmpty()
            val updatedAt = prefs.getLong("time_${template.id}", 0L).takeIf { it > 0L }
            template.copy(status = status, note = note, updatedAtEpochMillis = updatedAt)
        }

    fun updateStatus(id: String, status: TestCentreStatus, note: String = "") {
        val now = System.currentTimeMillis()
        prefs.edit()
            .putString("status_$id", status.name)
            .putString("note_$id", note.take(240))
            .putLong("time_$id", now)
            .apply()
        _checks.value = readAll()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
        _checks.value = readAll()
    }

    companion object {
        private const val PREFS_NAME = "habitvault_device_validation"
    }
}
