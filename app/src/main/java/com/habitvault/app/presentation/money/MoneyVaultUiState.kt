package com.habitvault.app.presentation.money

import com.habitvault.app.domain.detection.PendingTransaction
import com.habitvault.app.domain.finance.CombinedInsight
import com.habitvault.app.domain.finance.FinanceCategory
import com.habitvault.app.domain.finance.FinanceOverview
import com.habitvault.app.domain.finance.FinanceTransaction
import com.habitvault.app.domain.finance.HabitSavingsRule
import com.habitvault.app.domain.finance.RecurringOverviewSummary
import com.habitvault.app.domain.finance.RecurringRule
import com.habitvault.app.domain.finance.SavingsContribution
import com.habitvault.app.domain.finance.SavingsGoal
import com.habitvault.app.domain.finance.SpendingIntelligenceReport
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.model.Habit
import java.time.YearMonth

enum class MoneyVaultTab(val label: String) {
    OVERVIEW("Overview"),
    TRANSACTIONS("Transactions"),
    PENDING("Pending"),
    INSIGHTS("Insights"),
    BUDGETS("Budgets"),
    RECURRING("Recurring"),
    SAVINGS("Savings"),
    HABIT_RULES("Habit Rules")
}

data class MoneyVaultUiState(
    val isLoading: Boolean = true,
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedTab: MoneyVaultTab = MoneyVaultTab.TRANSACTIONS,
    val searchQuery: String = "",
    val selectedTypeFilter: TransactionType? = null,
    val categories: List<FinanceCategory> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(),
    val filteredTransactions: List<FinanceTransaction> = emptyList(),
    val pendingTransactions: List<PendingTransaction> = emptyList(),
    val recurringRules: List<RecurringRule> = emptyList(),
    val recurringOverview: RecurringOverviewSummary? = null,
    val intelligenceReport: SpendingIntelligenceReport? = null,
    val financialInsights: List<CombinedInsight> = emptyList(),
    val savingsGoals: List<SavingsGoal> = emptyList(),
    val pendingRewards: List<SavingsContribution> = emptyList(),
    val habitSavingsRules: List<HabitSavingsRule> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val overview: FinanceOverview? = null,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)
