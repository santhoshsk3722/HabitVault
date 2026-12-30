package com.habitvault.app.domain.testcentre

enum class TestCentreStatus(val label: String) {
    PASS("PASS"),
    FAIL("FAIL"),
    WARNING("WARNING"),
    BLOCKED("BLOCKED"),
    NOT_RUN("NOT RUN"),
    MANUAL_REQUIRED("MANUAL")
}

enum class TestCentreCategory(val code: String, val label: String) {
    APP_HEALTH("A", "Application Health"),
    HABITS("B", "Habit Tracking"),
    FINANCE("C", "Financial Module"),
    DATABASE("D", "Database & Integrity"),
    BACKUP("E", "Backup & Restore"),
    DETECTION("F", "Smart Detection"),
    REMINDERS_WIDGETS("G", "Reminders & Widgets"),
    UPDATE("H", "GitHub Online Update")
}

interface DiagnosticTestCase {
    val id: String
    val category: TestCentreCategory
    val name: String
    val description: String
    val troubleshootingHint: String
    val timeoutMs: Long get() = 15_000L
    suspend fun execute(): DiagnosticExecutionOutcome
}

data class DiagnosticExecutionOutcome(
    val status: TestCentreStatus,
    val message: String,
    val errorDetail: String? = null
)

data class TestCentreResult(
    val id: String,
    val category: TestCentreCategory,
    val name: String,
    val description: String,
    val status: TestCentreStatus = TestCentreStatus.NOT_RUN,
    val durationMs: Long = 0L,
    val executedAtEpochMillis: Long? = null,
    val message: String = "",
    val errorDetail: String? = null,
    val troubleshootingHint: String = ""
)

data class TestCentreSummary(
    val total: Int = 0,
    val passed: Int = 0,
    val failed: Int = 0,
    val warnings: Int = 0,
    val blocked: Int = 0,
    val notRun: Int = 0,
    val manualRequired: Int = 0,
    val totalDurationMs: Long = 0L,
    val lastExecutedAtEpochMillis: Long? = null
)

data class DeviceValidationCheck(
    val number: Int,
    val id: String,
    val title: String,
    val instruction: String,
    val status: TestCentreStatus = TestCentreStatus.NOT_RUN,
    val note: String = "",
    val updatedAtEpochMillis: Long? = null
)

val DEFAULT_DEVICE_VALIDATION_CHECKS: List<DeviceValidationCheck> = listOf(
    DeviceValidationCheck(1, "dv_01", "Application Installation and Launch", "Install/update APK without uninstalling and confirm Home screen opens cleanly."),
    DeviceValidationCheck(2, "dv_02", "Existing Data Preservation", "Verify prior habits, routines, logs, finance rows, and settings survived upgrade."),
    DeviceValidationCheck(3, "dv_03", "Habit Creation and Editing", "Create a standard/numeric/duration habit, edit details, and verify persistence."),
    DeviceValidationCheck(4, "dv_04", "Habit Completion and Streaks", "Complete/undo habits and log numeric/duration progress; check streak & ring updates."),
    DeviceValidationCheck(5, "dv_05", "Routine Creation and Completion", "Open Habits -> Routines, create/reorder a routine, move a habit, and complete all."),
    DeviceValidationCheck(6, "dv_06", "Reminder and Notification Delivery", "Schedule a reminder 2 minutes ahead and verify heads-up, Mark Complete, and Snooze 10m."),
    DeviceValidationCheck(7, "dv_07", "Home Screen Widget Functionality", "Pin/resize widget in dark & light themes and verify completion syncs with Room."),
    DeviceValidationCheck(8, "dv_08", "Manual Income and Expense Transactions", "Add income, expense, refund, and transfer; confirm transfer exclusion and refund netting."),
    DeviceValidationCheck(9, "dv_09", "Budget Creation and Tracking", "Create/edit budgets, toggle rollover, and test Copy from previous month."),
    DeviceValidationCheck(10, "dv_10", "Recurring Transaction Management", "Create/edit/pause/resume a recurring rule and verify no duplicates on app restart."),
    DeviceValidationCheck(11, "dv_11", "Savings Goals and Contributions", "Create goal with description, add/reverse contribution, test pause/complete/archive."),
    DeviceValidationCheck(12, "dv_12", "Financial Analytics and Insights", "Verify Money -> Insights and Analytics -> Money/Combined match real records."),
    DeviceValidationCheck(13, "dv_13", "SMS Transaction Detection", "Opt in to RECEIVE_SMS (allow Restricted Settings if prompted); confirm OTPs are ignored."),
    DeviceValidationCheck(14, "dv_14", "Payment Notification Detection", "Enable Notification Access for selected apps and verify real-event timestamps."),
    DeviceValidationCheck(15, "dv_15", "Pending Transaction Confirmation", "Verify detected items stay in Money -> Pending until confirmed; test Edit/Ignore/Later."),
    DeviceValidationCheck(16, "dv_16", "Duplicate Transaction Handling", "Confirm dual SMS + notification for same UTR collapses to 1 candidate."),
    DeviceValidationCheck(17, "dv_17", "Backup and Restore", "Export local JSON backup and restore; confirm zero duplicates and rejected malformed JSON."),
    DeviceValidationCheck(18, "dv_18", "Demo Mode and Appearance Settings", "Load & remove Demo Mode safely; test Dark/Light/System theme, motion, and haptics."),
    DeviceValidationCheck(19, "dv_19", "GitHub Online Update Discovery", "Run Check for updates in Settings and confirm live GitHub release detection."),
    DeviceValidationCheck(20, "dv_20", "Release Notes and Version Detection", "Verify latest version tag, publication date, and release notes display accurately."),
    DeviceValidationCheck(21, "dv_21", "APK Download and Installation Handoff", "Download a newer verified release and confirm Android installer handoff requires user confirmation."),
    DeviceValidationCheck(22, "dv_22", "Upgrade Data Preservation", "After upgrading via APK, verify Room data, preferences, reminders, and widgets remain intact."),
    DeviceValidationCheck(23, "dv_23", "Update Failure and Network Recovery", "Turn on Airplane mode, check for updates, confirm graceful error, then retry online.")
)
