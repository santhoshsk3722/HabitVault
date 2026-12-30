package com.habitvault.app.domain.finance

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface FinanceRepository {
    fun observeCategories(): Flow<List<FinanceCategory>>
    fun observeTransactions(): Flow<List<FinanceTransaction>>
    fun observeBudgets(): Flow<List<Budget>>
    fun observeRecurringRules(): Flow<List<RecurringRule>>
    fun observeSavingsGoals(): Flow<List<SavingsGoal>>
    fun observeSavingsContributions(): Flow<List<SavingsContribution>>
    fun observeHabitSavingsRules(): Flow<List<HabitSavingsRule>>

    suspend fun createTransaction(draft: FinanceTransactionDraft): Long
    suspend fun updateTransaction(id: Long, draft: FinanceTransactionDraft): Boolean
    suspend fun deleteTransaction(id: Long): Boolean

    suspend fun upsertBudget(draft: BudgetDraft): Long
    suspend fun deleteBudget(id: Long): Boolean
    suspend fun copyBudgetsFromPreviousMonth(targetMonth: java.time.YearMonth): Int

    suspend fun createRecurringRule(draft: RecurringRuleDraft): Long
    suspend fun updateRecurringRule(id: Long, draft: RecurringRuleDraft): Boolean
    suspend fun updateRecurringRuleStatus(id: Long, status: RecurringStatus): Boolean
    suspend fun deleteRecurringRule(id: Long): Boolean
    suspend fun processDueRecurringRules(upToDate: LocalDate): Int

    suspend fun createSavingsGoal(draft: SavingsGoalDraft): Long
    suspend fun updateSavingsGoal(id: Long, draft: SavingsGoalDraft): Boolean
    suspend fun setSavingsGoalStatus(id: Long, status: SavingsGoalStatus): Boolean
    suspend fun setSavingsGoalArchived(id: Long, archived: Boolean): Boolean
    suspend fun deleteSavingsGoal(id: Long): Boolean
    suspend fun addManualContribution(
        goalId: Long,
        type: SavingsContributionType,
        amountMinor: Long,
        date: LocalDate,
        note: String
    ): Long
    suspend fun updateContribution(id: Long, amountMinor: Long, note: String): Boolean
    suspend fun reverseContribution(id: Long): Boolean
    suspend fun confirmPendingReward(contributionId: Long): Boolean
    suspend fun dismissPendingReward(contributionId: Long): Boolean

    suspend fun createHabitSavingsRule(draft: HabitSavingsRuleDraft): Long
    suspend fun setHabitSavingsRuleEnabled(id: Long, enabled: Boolean): Boolean
    suspend fun deleteHabitSavingsRule(id: Long): Boolean
    suspend fun evaluateHabitSavingsRules(habitId: Long, date: LocalDate): Int
}
