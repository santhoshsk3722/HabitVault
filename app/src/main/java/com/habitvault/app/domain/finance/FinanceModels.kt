package com.habitvault.app.domain.finance

import java.time.LocalDate
import java.time.YearMonth

enum class FinanceCategoryType(val key: String, val label: String) {
    EXPENSE("EXPENSE", "Expense"),
    INCOME("INCOME", "Income");

    companion object {
        fun fromKey(key: String): FinanceCategoryType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EXPENSE
    }
}

enum class TransactionType(val key: String, val label: String) {
    EXPENSE("EXPENSE", "Expense"),
    INCOME("INCOME", "Income"),
    REFUND("REFUND", "Refund"),
    TRANSFER("TRANSFER", "Transfer");

    companion object {
        fun fromKey(key: String): TransactionType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: EXPENSE
    }
}

enum class RecurringFrequency(val key: String, val label: String) {
    DAILY("DAILY", "Daily"),
    WEEKLY("WEEKLY", "Weekly"),
    MONTHLY("MONTHLY", "Monthly"),
    YEARLY("YEARLY", "Yearly");

    companion object {
        fun fromKey(key: String): RecurringFrequency =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MONTHLY
    }
}

enum class RecurringStatus(val key: String, val label: String) {
    ACTIVE("ACTIVE", "Active"),
    PAUSED("PAUSED", "Paused"),
    CANCELLED("CANCELLED", "Cancelled");

    companion object {
        fun fromKey(key: String): RecurringStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ACTIVE
    }
}

enum class SavingsContributionType(val key: String, val label: String) {
    CONTRIBUTION("CONTRIBUTION", "Deposit"),
    WITHDRAWAL("WITHDRAWAL", "Withdrawal"),
    HABIT_REWARD("HABIT_REWARD", "Habit reward");

    companion object {
        fun fromKey(key: String): SavingsContributionType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CONTRIBUTION
    }
}

enum class ContributionStatus(val key: String) {
    CONFIRMED("CONFIRMED"),
    PENDING("PENDING");

    companion object {
        fun fromKey(key: String): ContributionStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CONFIRMED
    }
}

enum class HabitSavingsTriggerType(val key: String, val label: String) {
    DAILY_COMPLETION("DAILY_COMPLETION", "On daily completion"),
    WEEKLY_TARGET("WEEKLY_TARGET", "On weekly target met");

    companion object {
        fun fromKey(key: String): HabitSavingsTriggerType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DAILY_COMPLETION
    }
}

data class FinanceCategory(
    val id: Long,
    val name: String,
    val type: FinanceCategoryType,
    val iconKey: String,
    val colorKey: String,
    val sortOrder: Int,
    val isDemo: Boolean = false
)

data class FinanceTransaction(
    val id: Long,
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val categoryId: Long?,
    val merchant: String,
    val note: String,
    val paymentMethod: String,
    val accountLast4: String,
    val occurredDate: LocalDate,
    val occurredAtEpochMillis: Long,
    val recurringRuleId: Long? = null,
    val recurringOccurrenceDay: Long? = null,
    val createdAtEpochMillis: Long,
    val isDemo: Boolean = false
)

data class FinanceTransactionDraft(
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val categoryId: Long?,
    val merchant: String,
    val note: String,
    val paymentMethod: String,
    val accountLast4: String = "",
    val occurredDate: LocalDate
)

data class RecurringRule(
    val id: Long,
    val type: FinanceCategoryType,
    val title: String,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val categoryId: Long,
    val paymentMethod: String,
    val frequency: RecurringFrequency,
    val intervalCount: Int,
    val startDate: LocalDate,
    val nextOccurrenceDate: LocalDate,
    val endDate: LocalDate?,
    val status: RecurringStatus,
    val createdAtEpochMillis: Long,
    val isDemo: Boolean = false
)

data class RecurringRuleDraft(
    val type: FinanceCategoryType,
    val title: String,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val categoryId: Long,
    val paymentMethod: String,
    val frequency: RecurringFrequency,
    val intervalCount: Int = 1,
    val startDate: LocalDate,
    val endDate: LocalDate? = null
)

enum class SavingsGoalStatus(val key: String, val label: String) {
    ACTIVE("ACTIVE", "Active"),
    PAUSED("PAUSED", "Paused"),
    COMPLETED("COMPLETED", "Completed"),
    ARCHIVED("ARCHIVED", "Archived");

    companion object {
        fun fromKey(key: String?): SavingsGoalStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ACTIVE
    }
}

data class Budget(
    val id: Long,
    val yearMonth: YearMonth,
    val categoryId: Long?,
    val limitMinor: Long,
    val currencyCode: String = "INR",
    val alertThresholdPercent: Int = 80,
    val rolloverEnabled: Boolean = false,
    val isDemo: Boolean = false
)

data class BudgetDraft(
    val yearMonth: YearMonth,
    val categoryId: Long?,
    val limitMinor: Long,
    val currencyCode: String = "INR",
    val alertThresholdPercent: Int = 80,
    val rolloverEnabled: Boolean = false
)

data class SavingsGoal(
    val id: Long,
    val name: String,
    val description: String = "",
    val targetMinor: Long,
    val currencyCode: String = "INR",
    val targetDate: LocalDate?,
    val iconKey: String,
    val colorKey: String,
    val status: SavingsGoalStatus = SavingsGoalStatus.ACTIVE,
    val isArchived: Boolean,
    val createdAtEpochMillis: Long,
    val isDemo: Boolean = false
)

data class SavingsGoalDraft(
    val name: String,
    val description: String = "",
    val targetMinor: Long,
    val currencyCode: String = "INR",
    val targetDate: LocalDate? = null,
    val iconKey: String = "star",
    val colorKey: String = "emerald"
)

data class SavingsContribution(
    val id: Long,
    val goalId: Long,
    val type: SavingsContributionType,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val date: LocalDate,
    val note: String,
    val sourceHabitId: Long?,
    val sourceRuleId: Long?,
    val status: ContributionStatus,
    val createdAtEpochMillis: Long,
    val isDemo: Boolean = false
)

data class HabitSavingsRule(
    val id: Long,
    val habitId: Long,
    val goalId: Long,
    val triggerType: HabitSavingsTriggerType,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val requiresConfirmation: Boolean,
    val isEnabled: Boolean,
    val isDemo: Boolean = false
)

data class HabitSavingsRuleDraft(
    val habitId: Long,
    val goalId: Long,
    val triggerType: HabitSavingsTriggerType,
    val amountMinor: Long,
    val currencyCode: String = "INR",
    val requiresConfirmation: Boolean = true
)

data class BudgetStatus(
    val budget: Budget,
    val categoryName: String,
    val spentMinor: Long,
    val remainingMinor: Long,
    val exceededMinor: Long,
    val percentUsed: Int,
    val isAlertTriggered: Boolean,
    val isExceeded: Boolean
)

data class SavingsGoalProgress(
    val goal: SavingsGoal,
    val confirmedSavedMinor: Long,
    val pendingMinor: Long,
    val habitRewardMinor: Long,
    val progressFraction: Float,
    val percentComplete: Int,
    val contributions: List<SavingsContribution> = emptyList(),
    val estimatedDaysToTarget: Int? = null
)

data class CategorySpendSlice(
    val categoryId: Long?,
    val categoryName: String,
    val colorKey: String,
    val netSpendMinor: Long
)

data class MonthlyCashflowPoint(
    val yearMonth: YearMonth,
    val label: String,
    val incomeMinor: Long,
    val netExpenseMinor: Long
)

data class FinanceMonthSummary(
    val yearMonth: YearMonth,
    val incomeMinor: Long,
    val grossExpenseMinor: Long,
    val refundMinor: Long,
    val netExpenseMinor: Long,
    val transferMinor: Long,
    val netCashflowMinor: Long,
    val savingsRatePercent: Int?,
    val overallBudgetStatus: BudgetStatus?,
    val categoryBudgetStatuses: List<BudgetStatus>,
    val spendByCategory: List<CategorySpendSlice>
)

data class FinanceOverview(
    val monthSummary: FinanceMonthSummary,
    val totalConfirmedSavingsMinor: Long,
    val totalHabitRewardSavingsMinor: Long,
    val pendingHabitRewardCount: Int,
    val pendingHabitRewardMinor: Long,
    val sixMonthTrend: List<MonthlyCashflowPoint>,
    val goalProgressList: List<SavingsGoalProgress>
)

data class CombinedInsight(
    val title: String,
    val message: String,
    val tone: InsightTone
)

enum class InsightTone {
    POSITIVE,
    INFO,
    WARNING
}

val DEFAULT_PAYMENT_METHODS: List<String> = listOf(
    "UPI",
    "Card",
    "Cash",
    "Bank Transfer",
    "Net Banking"
)
