package com.habitvault.app.presentation.money

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.habitvault.app.domain.detection.PendingConfirmationDraft
import com.habitvault.app.domain.detection.PendingTransaction
import com.habitvault.app.domain.detection.TransactionDetectionRepository
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.ContributionStatus
import com.habitvault.app.domain.finance.FinanceAnalyticsCalculator
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceRepository
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.FinancialInsightsEngine
import com.habitvault.app.domain.finance.HabitSavingsRuleDraft
import com.habitvault.app.domain.finance.HabitSavingsTriggerType
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringStatus
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoalDraft
import com.habitvault.app.domain.finance.SavingsGoalStatus
import com.habitvault.app.domain.finance.SpendingIntelligenceCalculator
import com.habitvault.app.domain.finance.TransactionType
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

class MoneyVaultViewModel(
    private val financeRepository: FinanceRepository,
    private val habitRepository: HabitRepository,
    private val currentDateProvider: CurrentDateProvider,
    private val detectionRepository: TransactionDetectionRepository? = null
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonth.from(currentDateProvider.currentDate.value))
    private val selectedTabFlow = MutableStateFlow(MoneyVaultTab.TRANSACTIONS)
    private val searchQueryFlow = MutableStateFlow("")
    private val typeFilterFlow = MutableStateFlow<TransactionType?>(null)
    private val feedbackFlow = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            runCatching {
                financeRepository.processDueRecurringRules(currentDateProvider.currentDate.value)
            }
        }
    }

    private data class FinanceStreams(
        val categories: List<com.habitvault.app.domain.finance.FinanceCategory>,
        val transactions: List<com.habitvault.app.domain.finance.FinanceTransaction>,
        val budgets: List<com.habitvault.app.domain.finance.Budget>,
        val recurringRules: List<com.habitvault.app.domain.finance.RecurringRule>,
        val goals: List<com.habitvault.app.domain.finance.SavingsGoal>,
        val contributions: List<com.habitvault.app.domain.finance.SavingsContribution>,
        val habitRules: List<com.habitvault.app.domain.finance.HabitSavingsRule>,
        val habits: List<com.habitvault.app.domain.model.Habit>
    )

    private val streamsFlow = combine(
        combine(
            financeRepository.observeCategories(),
            financeRepository.observeTransactions(),
            financeRepository.observeBudgets(),
            financeRepository.observeRecurringRules()
        ) { cats, tx, budgets, rec -> listOf(cats, tx, budgets, rec) },
        combine(
            financeRepository.observeSavingsGoals(),
            financeRepository.observeSavingsContributions(),
            financeRepository.observeHabitSavingsRules(),
            habitRepository.observeActiveHabits()
        ) { goals, contribs, hRules, habits -> listOf(goals, contribs, hRules, habits) }
    ) { first, second ->
        @Suppress("UNCHECKED_CAST")
        FinanceStreams(
            categories = first[0] as List<com.habitvault.app.domain.finance.FinanceCategory>,
            transactions = first[1] as List<com.habitvault.app.domain.finance.FinanceTransaction>,
            budgets = first[2] as List<com.habitvault.app.domain.finance.Budget>,
            recurringRules = first[3] as List<com.habitvault.app.domain.finance.RecurringRule>,
            goals = second[0] as List<com.habitvault.app.domain.finance.SavingsGoal>,
            contributions = second[1] as List<com.habitvault.app.domain.finance.SavingsContribution>,
            habitRules = second[2] as List<com.habitvault.app.domain.finance.HabitSavingsRule>,
            habits = second[3] as List<com.habitvault.app.domain.model.Habit>
        )
    }

    private val pendingFlow = detectionRepository?.observePendingTransactions()
        ?: kotlinx.coroutines.flow.flowOf(emptyList())

    val uiState: StateFlow<MoneyVaultUiState> = combine(
        streamsFlow,
        pendingFlow,
        selectedMonthFlow,
        combine(selectedTabFlow, searchQueryFlow, combine(typeFilterFlow, feedbackFlow) { t, f -> t to f }) { tab, q, tf ->
            Triple(tab, q, tf)
        }
    ) { data, pendingList, month, (tab, query, typeFeedback) ->
        val (typeFilter, feedback) = typeFeedback
        val catNames = data.categories.associate { it.id to it.name }
        val q = query.trim().lowercase()
        val monthTx = data.transactions.filter { YearMonth.from(it.occurredDate) == month }
        val filtered = monthTx.filter { tx ->
            val typeOk = typeFilter == null || tx.type == typeFilter
            val queryOk = q.isEmpty() ||
                tx.merchant.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.paymentMethod.lowercase().contains(q) ||
                (tx.categoryId?.let { catNames[it]?.lowercase()?.contains(q) } == true)
            typeOk && queryOk
        }
        val overview = FinanceAnalyticsCalculator.buildOverview(
            anchorMonth = month,
            transactions = data.transactions,
            categories = data.categories,
            budgets = data.budgets,
            goals = data.goals,
            contributions = data.contributions
        )
        val pendingRewards = data.contributions.filter { it.status == ContributionStatus.PENDING }
        val today = currentDateProvider.currentDate.value
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        val intelligenceReport = SpendingIntelligenceCalculator.buildReport(
            transactions = data.transactions,
            categories = data.categories,
            startDate = monthStart,
            endDate = monthEnd,
            comparisonMonth = month
        )
        val recurringOverview = SpendingIntelligenceCalculator.buildRecurringOverview(
            rules = data.recurringRules,
            today = today
        )
        val insights = FinancialInsightsEngine.generate(
            currentMonth = month,
            today = today,
            transactions = data.transactions,
            categories = data.categories,
            budgets = data.budgets,
            goals = overview.goalProgressList,
            recurringRules = data.recurringRules
        )

        MoneyVaultUiState(
            isLoading = false,
            selectedMonth = month,
            selectedTab = tab,
            searchQuery = query,
            selectedTypeFilter = typeFilter,
            categories = data.categories,
            transactions = monthTx,
            filteredTransactions = filtered,
            pendingTransactions = pendingList,
            recurringRules = data.recurringRules,
            recurringOverview = recurringOverview,
            intelligenceReport = intelligenceReport,
            financialInsights = insights,
            savingsGoals = data.goals,
            pendingRewards = pendingRewards,
            habitSavingsRules = data.habitRules,
            habits = data.habits,
            overview = overview,
            feedbackMessage = feedback
        )
    }
        .catch { e ->
            emit(MoneyVaultUiState(isLoading = false, errorMessage = e.message ?: "Unable to load Money Vault."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MoneyVaultUiState(isLoading = true)
        )

    fun selectTab(tab: MoneyVaultTab) {
        selectedTabFlow.value = tab
    }

    fun previousMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.plusMonths(1)
    }

    fun onSearchChange(value: String) {
        searchQueryFlow.value = value
    }

    fun selectTypeFilter(type: TransactionType?) {
        typeFilterFlow.value = if (typeFilterFlow.value == type) null else type
    }

    fun consumeFeedback() {
        feedbackFlow.value = null
    }

    fun saveTransaction(
        editingId: Long?,
        type: TransactionType,
        amountMinor: Long,
        categoryId: Long?,
        merchant: String,
        note: String,
        paymentMethod: String,
        occurredDate: LocalDate
    ) {
        viewModelScope.launch {
            runCatching {
                val draft = FinanceTransactionDraft(
                    type = type,
                    amountMinor = amountMinor,
                    categoryId = categoryId,
                    merchant = merchant,
                    note = note,
                    paymentMethod = paymentMethod,
                    occurredDate = occurredDate
                )
                if (editingId != null) {
                    financeRepository.updateTransaction(editingId, draft)
                    "Transaction updated."
                } else {
                    financeRepository.createTransaction(draft)
                    "${type.label} saved."
                }
            }.onSuccess { feedbackFlow.value = it }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to save transaction." }
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.deleteTransaction(id) }
                .onSuccess { feedbackFlow.value = "Transaction deleted." }
        }
    }

    fun saveBudget(categoryId: Long?, limitMinor: Long, alertThresholdPercent: Int, rolloverEnabled: Boolean = false) {
        viewModelScope.launch {
            runCatching {
                financeRepository.upsertBudget(
                    BudgetDraft(
                        yearMonth = selectedMonthFlow.value,
                        categoryId = categoryId,
                        limitMinor = limitMinor,
                        alertThresholdPercent = alertThresholdPercent,
                        rolloverEnabled = rolloverEnabled
                    )
                )
            }.onSuccess { feedbackFlow.value = "Budget saved." }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to save budget." }
        }
    }

    fun copyBudgetsFromPreviousMonth() {
        viewModelScope.launch {
            runCatching { financeRepository.copyBudgetsFromPreviousMonth(selectedMonthFlow.value) }
                .onSuccess { count ->
                    feedbackFlow.value = if (count > 0) "Copied $count budget(s) from last month." else "No new budgets to copy from last month."
                }
        }
    }

    fun deleteBudget(id: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.deleteBudget(id) }
                .onSuccess { feedbackFlow.value = "Budget removed." }
        }
    }

    fun updateRecurringRule(
        id: Long,
        type: FinanceCategoryType,
        title: String,
        amountMinor: Long,
        categoryId: Long,
        paymentMethod: String,
        frequency: RecurringFrequency
    ) {
        viewModelScope.launch {
            runCatching {
                financeRepository.updateRecurringRule(
                    id,
                    RecurringRuleDraft(
                        type = type,
                        title = title,
                        amountMinor = amountMinor,
                        categoryId = categoryId,
                        paymentMethod = paymentMethod,
                        frequency = frequency,
                        startDate = currentDateProvider.currentDate.value
                    )
                )
            }.onSuccess { feedbackFlow.value = "Recurring rule updated." }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to update rule." }
        }
    }

    fun createRecurringRule(
        type: FinanceCategoryType,
        title: String,
        amountMinor: Long,
        categoryId: Long,
        paymentMethod: String,
        frequency: RecurringFrequency,
        startDate: LocalDate
    ) {
        viewModelScope.launch {
            runCatching {
                financeRepository.createRecurringRule(
                    RecurringRuleDraft(
                        type = type,
                        title = title,
                        amountMinor = amountMinor,
                        categoryId = categoryId,
                        paymentMethod = paymentMethod,
                        frequency = frequency,
                        startDate = startDate
                    )
                )
                financeRepository.processDueRecurringRules(currentDateProvider.currentDate.value)
            }.onSuccess { feedbackFlow.value = "Recurring rule created." }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to create rule." }
        }
    }

    fun setRecurringStatus(id: Long, status: RecurringStatus) {
        viewModelScope.launch {
            runCatching { financeRepository.updateRecurringRuleStatus(id, status) }
                .onSuccess { feedbackFlow.value = "Recurring rule ${status.label.lowercase()}." }
        }
    }

    fun deleteRecurringRule(id: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.deleteRecurringRule(id) }
                .onSuccess { feedbackFlow.value = "Recurring rule deleted." }
        }
    }

    fun createSavingsGoal(name: String, description: String, targetMinor: Long, targetDate: LocalDate?) {
        viewModelScope.launch {
            runCatching {
                financeRepository.createSavingsGoal(
                    SavingsGoalDraft(name = name, description = description, targetMinor = targetMinor, targetDate = targetDate)
                )
            }.onSuccess { feedbackFlow.value = "Savings goal created." }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to create goal." }
        }
    }

    fun updateSavingsGoal(id: Long, name: String, description: String, targetMinor: Long, targetDate: LocalDate?) {
        viewModelScope.launch {
            runCatching {
                financeRepository.updateSavingsGoal(
                    id,
                    SavingsGoalDraft(name = name, description = description, targetMinor = targetMinor, targetDate = targetDate)
                )
            }.onSuccess { feedbackFlow.value = "Savings goal updated." }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to update goal." }
        }
    }

    fun setSavingsGoalStatus(id: Long, status: SavingsGoalStatus) {
        viewModelScope.launch {
            runCatching { financeRepository.setSavingsGoalStatus(id, status) }
                .onSuccess { feedbackFlow.value = "Goal marked ${status.label.lowercase()}." }
        }
    }

    fun reverseContribution(contributionId: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.reverseContribution(contributionId) }
                .onSuccess { feedbackFlow.value = "Contribution reversed." }
        }
    }

    fun addContribution(goalId: Long, type: SavingsContributionType, amountMinor: Long, note: String) {
        viewModelScope.launch {
            runCatching {
                financeRepository.addManualContribution(
                    goalId = goalId,
                    type = type,
                    amountMinor = amountMinor,
                    date = currentDateProvider.currentDate.value,
                    note = note
                )
            }.onSuccess {
                feedbackFlow.value = if (type == SavingsContributionType.WITHDRAWAL) "Withdrawal recorded." else "Added to goal."
            }.onFailure { feedbackFlow.value = it.message ?: "Unable to update goal." }
        }
    }

    fun deleteSavingsGoal(id: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.deleteSavingsGoal(id) }
                .onSuccess { feedbackFlow.value = "Savings goal deleted." }
        }
    }

    fun confirmReward(contributionId: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.confirmPendingReward(contributionId) }
                .onSuccess { feedbackFlow.value = "Habit reward confirmed and added to savings." }
        }
    }

    fun dismissReward(contributionId: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.dismissPendingReward(contributionId) }
                .onSuccess { feedbackFlow.value = "Pending reward dismissed." }
        }
    }

    fun createHabitSavingsRule(
        habitId: Long,
        goalId: Long,
        triggerType: HabitSavingsTriggerType,
        amountMinor: Long,
        requiresConfirmation: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                financeRepository.createHabitSavingsRule(
                    HabitSavingsRuleDraft(
                        habitId = habitId,
                        goalId = goalId,
                        triggerType = triggerType,
                        amountMinor = amountMinor,
                        requiresConfirmation = requiresConfirmation
                    )
                )
            }.onSuccess { feedbackFlow.value = "Habit-savings rule created." }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to create habit rule." }
        }
    }

    fun toggleHabitSavingsRule(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            runCatching { financeRepository.setHabitSavingsRuleEnabled(id, enabled) }
        }
    }

    fun deleteHabitSavingsRule(id: Long) {
        viewModelScope.launch {
            runCatching { financeRepository.deleteHabitSavingsRule(id) }
                .onSuccess { feedbackFlow.value = "Habit-savings rule removed." }
        }
    }

    fun confirmPendingTransaction(pendingId: Long, draft: PendingConfirmationDraft) {
        val repo = detectionRepository ?: return
        viewModelScope.launch {
            runCatching { repo.confirmAndSave(pendingId, draft) }
                .onSuccess { txId ->
                    feedbackFlow.value = if (txId != null) {
                        "Transaction confirmed and saved."
                    } else {
                        "Candidate was already handled."
                    }
                }
                .onFailure { feedbackFlow.value = it.message ?: "Unable to confirm transaction." }
        }
    }

    fun ignorePendingTransaction(pendingId: Long) {
        val repo = detectionRepository ?: return
        viewModelScope.launch {
            runCatching { repo.ignorePending(pendingId) }
                .onSuccess { feedbackFlow.value = "Candidate ignored." }
        }
    }

    fun markPendingAlreadyRecorded(pendingId: Long) {
        val repo = detectionRepository ?: return
        viewModelScope.launch {
            runCatching { repo.markAlreadyRecorded(pendingId) }
                .onSuccess { feedbackFlow.value = "Marked as already recorded." }
        }
    }

    class Factory(
        private val financeRepository: FinanceRepository,
        private val habitRepository: HabitRepository,
        private val currentDateProvider: CurrentDateProvider,
        private val detectionRepository: TransactionDetectionRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MoneyVaultViewModel::class.java)) {
                return MoneyVaultViewModel(financeRepository, habitRepository, currentDateProvider, detectionRepository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
