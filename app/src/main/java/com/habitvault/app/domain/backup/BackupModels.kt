package com.habitvault.app.domain.backup

data class BackupCategory(
    val id: Long,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int
)

data class BackupRoutine(
    val id: Long,
    val name: String,
    val description: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int,
    val startTimeMinutes: Int,
    val endTimeMinutes: Int,
    val createdAtEpochMillis: Long
)

data class BackupHabit(
    val id: Long,
    val name: String,
    val description: String,
    val isArchived: Boolean,
    val createdAtEpochMillis: Long,
    val categoryId: Long,
    val iconKey: String,
    val colorKey: String,
    val frequencyType: String,
    val weekdaysMask: Int,
    val weeklyTargetCount: Int,
    val reminderMinutesOfDay: Int?,
    val startDateEpochDay: Long,
    val routineId: Long? = null,
    val routineSortOrder: Int = 0,
    val trackingType: String = "STANDARD",
    val targetValueScaled: Long? = null,
    val targetUnit: String = "",
    val targetDescription: String = ""
)

data class BackupProgressEntry(
    val id: Long,
    val habitId: Long,
    val dateEpochDay: Long,
    val valueScaled: Long,
    val note: String,
    val createdAtEpochMillis: Long
)

data class BackupCompletionLog(
    val id: Long,
    val habitId: Long,
    val dateEpochDay: Long,
    val completedAtEpochMillis: Long
)

data class BackupPreferences(
    val hasPromptedExactAlarm: Boolean = false,
    val reminderDedupEpochDay: Long? = null,
    val reminderDedupHabitIds: Set<Long> = emptySet()
)

data class BackupPayload(
    val format: String = FORMAT_ID,
    val backupVersion: Int = CURRENT_BACKUP_VERSION,
    val dbSchemaVersion: Int = CURRENT_DB_SCHEMA_VERSION,
    val exportedAtEpochMillis: Long,
    val appVersionName: String,
    val categories: List<BackupCategory>,
    val routines: List<BackupRoutine> = emptyList(),
    val habits: List<BackupHabit>,
    val completionLogs: List<BackupCompletionLog>,
    val progressEntries: List<BackupProgressEntry> = emptyList(),
    val preferences: BackupPreferences = BackupPreferences()
) {
    fun toSummary(): BackupSummary = BackupSummary(
        categoryCount = categories.size,
        routineCount = routines.size,
        habitCount = habits.size,
        archivedHabitCount = habits.count { it.isArchived },
        completionLogCount = completionLogs.size,
        progressEntryCount = progressEntries.size,
        exportedAtEpochMillis = exportedAtEpochMillis,
        appVersionName = appVersionName
    )

    companion object {
        const val FORMAT_ID = "habitvault-backup"
        const val CURRENT_BACKUP_VERSION = 1
        const val CURRENT_DB_SCHEMA_VERSION = 5
    }
}

data class BackupSummary(
    val categoryCount: Int,
    val habitCount: Int,
    val archivedHabitCount: Int,
    val completionLogCount: Int,
    val exportedAtEpochMillis: Long,
    val appVersionName: String,
    val routineCount: Int = 0,
    val progressEntryCount: Int = 0
)

sealed interface BackupParseResult {
    data class Success(val payload: BackupPayload) : BackupParseResult
    data class Failure(val errorMessage: String) : BackupParseResult
}
