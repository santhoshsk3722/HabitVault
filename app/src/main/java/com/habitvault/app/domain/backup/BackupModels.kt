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

data class BackupFinanceCategory(
    val id: Long,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int
)

data class BackupRecurringRule(
    val id: Long,
    val type: String,
    val title: String,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val categoryId: Long,
    val paymentMethod: String = "UPI",
    val frequency: String,
    val intervalCount: Int = 1,
    val startDateEpochDay: Long,
    val nextOccurrenceEpochDay: Long,
    val endDateEpochDay: Long? = null,
    val status: String = "ACTIVE",
    val createdAtEpochMillis: Long
)

data class BackupTransaction(
    val id: Long,
    val type: String,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val categoryId: Long? = null,
    val merchant: String = "",
    val note: String = "",
    val paymentMethod: String = "UPI",
    val accountLast4: String = "",
    val occurredDateEpochDay: Long,
    val occurredAtEpochMillis: Long,
    val recurringRuleId: Long? = null,
    val recurringOccurrenceDay: Long? = null,
    val createdAtEpochMillis: Long
)

data class BackupBudget(
    val id: Long,
    val yearMonth: String,
    val categoryId: Long? = null,
    val limitMinor: Long,
    val currencyCode: String = "INR",
    val alertThresholdPercent: Int = 80,
    val rolloverEnabled: Boolean = false
)

data class BackupSavingsGoal(
    val id: Long,
    val name: String,
    val description: String = "",
    val targetMinor: Long,
    val currencyCode: String = "INR",
    val targetDateEpochDay: Long? = null,
    val iconKey: String = "star",
    val colorKey: String = "emerald",
    val status: String = "ACTIVE",
    val isArchived: Boolean = false,
    val createdAtEpochMillis: Long
)

data class BackupSavingsContribution(
    val id: Long,
    val goalId: Long,
    val type: String,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val dateEpochDay: Long,
    val note: String = "",
    val sourceHabitId: Long? = null,
    val sourceRuleId: Long? = null,
    val status: String = "CONFIRMED",
    val createdAtEpochMillis: Long
)

data class BackupHabitSavingsRule(
    val id: Long,
    val habitId: Long,
    val goalId: Long,
    val triggerType: String = "DAILY_COMPLETION",
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val requiresConfirmation: Boolean = true,
    val isEnabled: Boolean = true
)

data class BackupFinanceBundle(
    val categories: List<BackupFinanceCategory> = emptyList(),
    val recurringRules: List<BackupRecurringRule> = emptyList(),
    val transactions: List<BackupTransaction> = emptyList(),
    val budgets: List<BackupBudget> = emptyList(),
    val savingsGoals: List<BackupSavingsGoal> = emptyList(),
    val savingsContributions: List<BackupSavingsContribution> = emptyList(),
    val habitSavingsRules: List<BackupHabitSavingsRule> = emptyList()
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
    val finance: BackupFinanceBundle? = null,
    val preferences: BackupPreferences = BackupPreferences()
) {
    fun toSummary(): BackupSummary = BackupSummary(
        categoryCount = categories.size,
        routineCount = routines.size,
        habitCount = habits.size,
        archivedHabitCount = habits.count { it.isArchived },
        completionLogCount = completionLogs.size,
        progressEntryCount = progressEntries.size,
        transactionCount = finance?.transactions?.size ?: 0,
        savingsGoalCount = finance?.savingsGoals?.size ?: 0,
        exportedAtEpochMillis = exportedAtEpochMillis,
        appVersionName = appVersionName
    )

    companion object {
        const val FORMAT_ID = "habitvault-backup"
        const val CURRENT_BACKUP_VERSION = 1
        const val CURRENT_DB_SCHEMA_VERSION = 9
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
    val progressEntryCount: Int = 0,
    val transactionCount: Int = 0,
    val savingsGoalCount: Int = 0
)

sealed interface BackupParseResult {
    data class Success(val payload: BackupPayload) : BackupParseResult
    data class Failure(val errorMessage: String) : BackupParseResult
}
