package com.habitvault.app.data.finance

import androidx.room.withTransaction
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.BudgetEntity
import com.habitvault.app.data.local.entity.HabitSavingsRuleEntity
import com.habitvault.app.data.local.entity.RecurringRuleEntity
import com.habitvault.app.data.local.entity.SavingsContributionEntity
import com.habitvault.app.data.local.entity.SavingsGoalEntity
import com.habitvault.app.data.local.entity.TransactionEntity
import com.habitvault.app.domain.finance.Budget
import com.habitvault.app.domain.finance.BudgetDraft
import com.habitvault.app.domain.finance.ContributionStatus
import com.habitvault.app.domain.finance.FinanceCategory
import com.habitvault.app.domain.finance.FinanceRepository
import com.habitvault.app.domain.finance.FinanceTransaction
import com.habitvault.app.domain.finance.FinanceTransactionDraft
import com.habitvault.app.domain.finance.HabitSavingsRule
import com.habitvault.app.domain.finance.HabitSavingsRuleDraft
import com.habitvault.app.domain.finance.HabitSavingsTriggerType
import com.habitvault.app.domain.finance.RecurringRule
import com.habitvault.app.domain.finance.RecurringRuleDraft
import com.habitvault.app.domain.finance.RecurringScheduleCalculator
import com.habitvault.app.domain.finance.RecurringStatus
import com.habitvault.app.domain.finance.SavingsContribution
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoal
import com.habitvault.app.domain.finance.SavingsGoalDraft
import com.habitvault.app.domain.finance.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class FinanceRepositoryImpl(
    private val database: HabitVaultDatabase,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) : FinanceRepository {

    private val financeDao = database.financeDao()
    private val habitDao = database.habitDao()
    private val completionLogDao = database.habitCompletionLogDao()

    override fun observeCategories(): Flow<List<FinanceCategory>> =
        financeDao.observeCategories().map { list -> list.map { it.toDomain() } }

    override fun observeTransactions(): Flow<List<FinanceTransaction>> =
        financeDao.observeTransactions().map { list -> list.map { it.toDomain() } }

    override fun observeBudgets(): Flow<List<Budget>> =
        financeDao.observeBudgets().map { list -> list.map { it.toDomain() } }

    override fun observeRecurringRules(): Flow<List<RecurringRule>> =
        financeDao.observeRecurringRules().map { list -> list.map { it.toDomain() } }

    override fun observeSavingsGoals(): Flow<List<SavingsGoal>> =
        financeDao.observeSavingsGoals().map { list -> list.map { it.toDomain() } }

    override fun observeSavingsContributions(): Flow<List<SavingsContribution>> =
        financeDao.observeSavingsContributions().map { list -> list.map { it.toDomain() } }

    override fun observeHabitSavingsRules(): Flow<List<HabitSavingsRule>> =
        financeDao.observeHabitSavingsRules().map { list -> list.map { it.toDomain() } }

    override suspend fun createTransaction(draft: FinanceTransactionDraft): Long {
        require(draft.amountMinor > 0L) { "Amount must be positive." }
        val now = nowEpochMillis()
        val occurredAt = draft.occurredDate.atTime(12, 0).atZone(zoneIdProvider()).toInstant().toEpochMilli()
        val resolvedCategoryId = if (draft.type == TransactionType.TRANSFER) null else draft.categoryId
        return financeDao.insertTransaction(
            TransactionEntity(
                type = draft.type.key,
                amountMinor = draft.amountMinor,
                currencyCode = draft.currencyCode,
                categoryId = resolvedCategoryId,
                merchant = draft.merchant.trim(),
                note = draft.note.trim(),
                paymentMethod = draft.paymentMethod.trim().ifEmpty { "UPI" },
                accountLast4 = draft.accountLast4.trim().take(4),
                occurredDateEpochDay = draft.occurredDate.toEpochDay(),
                occurredAtEpochMillis = occurredAt,
                createdAtEpochMillis = now
            )
        )
    }

    override suspend fun updateTransaction(id: Long, draft: FinanceTransactionDraft): Boolean {
        require(draft.amountMinor > 0L) { "Amount must be positive." }
        val existing = financeDao.getTransactionById(id) ?: return false
        val occurredAt = draft.occurredDate.atTime(12, 0).atZone(zoneIdProvider()).toInstant().toEpochMilli()
        val resolvedCategoryId = if (draft.type == TransactionType.TRANSFER) null else draft.categoryId
        return financeDao.updateTransaction(
            existing.copy(
                type = draft.type.key,
                amountMinor = draft.amountMinor,
                currencyCode = draft.currencyCode,
                categoryId = resolvedCategoryId,
                merchant = draft.merchant.trim(),
                note = draft.note.trim(),
                paymentMethod = draft.paymentMethod.trim().ifEmpty { "UPI" },
                accountLast4 = draft.accountLast4.trim().take(4),
                occurredDateEpochDay = draft.occurredDate.toEpochDay(),
                occurredAtEpochMillis = occurredAt
            )
        ) > 0
    }

    override suspend fun deleteTransaction(id: Long): Boolean =
        financeDao.deleteTransactionById(id) > 0

    override suspend fun upsertBudget(draft: BudgetDraft): Long {
        require(draft.limitMinor > 0L) { "Budget limit must be positive." }
        val ym = draft.yearMonth.toString()
        val threshold = draft.alertThresholdPercent.coerceIn(10, 100)
        return database.withTransaction {
            val existing = financeDao.findBudget(ym, draft.categoryId, isDemo = false)
            if (existing != null) {
                financeDao.updateBudget(
                    existing.copy(
                        limitMinor = draft.limitMinor,
                        currencyCode = draft.currencyCode,
                        alertThresholdPercent = threshold,
                        rolloverEnabled = draft.rolloverEnabled
                    )
                )
                existing.id
            } else {
                financeDao.insertBudget(
                    BudgetEntity(
                        yearMonth = ym,
                        categoryId = draft.categoryId,
                        limitMinor = draft.limitMinor,
                        currencyCode = draft.currencyCode,
                        alertThresholdPercent = threshold,
                        rolloverEnabled = draft.rolloverEnabled
                    )
                )
            }
        }
    }

    override suspend fun deleteBudget(id: Long): Boolean =
        financeDao.deleteBudgetById(id) > 0

    override suspend fun copyBudgetsFromPreviousMonth(targetMonth: java.time.YearMonth): Int {
        val prevYm = targetMonth.minusMonths(1).toString()
        val targetYm = targetMonth.toString()
        return database.withTransaction {
            val prevBudgets = financeDao.getGenuineBudgets().filter { it.yearMonth == prevYm }
            var copied = 0
            for (b in prevBudgets) {
                val existing = financeDao.findBudget(targetYm, b.categoryId, isDemo = false)
                if (existing == null) {
                    financeDao.insertBudget(
                        BudgetEntity(
                            yearMonth = targetYm,
                            categoryId = b.categoryId,
                            limitMinor = b.limitMinor,
                            currencyCode = b.currencyCode,
                            alertThresholdPercent = b.alertThresholdPercent,
                            rolloverEnabled = b.rolloverEnabled
                        )
                    )
                    copied++
                }
            }
            copied
        }
    }

    override suspend fun createRecurringRule(draft: RecurringRuleDraft): Long {
        require(draft.title.isNotBlank()) { "Title is required." }
        require(draft.amountMinor > 0L) { "Amount must be positive." }
        require(draft.intervalCount >= 1) { "Interval must be at least 1." }
        val startEpoch = draft.startDate.toEpochDay()
        return financeDao.insertRecurringRule(
            RecurringRuleEntity(
                type = draft.type.key,
                title = draft.title.trim(),
                amountMinor = draft.amountMinor,
                currencyCode = draft.currencyCode,
                categoryId = draft.categoryId,
                paymentMethod = draft.paymentMethod.trim().ifEmpty { "UPI" },
                frequency = draft.frequency.key,
                intervalCount = draft.intervalCount,
                startDateEpochDay = startEpoch,
                nextOccurrenceEpochDay = startEpoch,
                endDateEpochDay = draft.endDate?.toEpochDay(),
                status = RecurringStatus.ACTIVE.key,
                createdAtEpochMillis = nowEpochMillis()
            )
        )
    }

    override suspend fun updateRecurringRule(id: Long, draft: RecurringRuleDraft): Boolean {
        require(draft.title.isNotBlank()) { "Title is required." }
        require(draft.amountMinor > 0L) { "Amount must be positive." }
        require(draft.intervalCount >= 1) { "Interval must be at least 1." }
        val existing = financeDao.getRecurringRuleById(id) ?: return false
        return financeDao.updateRecurringRule(
            existing.copy(
                type = draft.type.key,
                title = draft.title.trim(),
                amountMinor = draft.amountMinor,
                currencyCode = draft.currencyCode,
                categoryId = draft.categoryId,
                paymentMethod = draft.paymentMethod.trim().ifEmpty { "UPI" },
                frequency = draft.frequency.key,
                intervalCount = draft.intervalCount,
                endDateEpochDay = draft.endDate?.toEpochDay()
            )
        ) > 0
    }

    override suspend fun updateRecurringRuleStatus(id: Long, status: RecurringStatus): Boolean {
        val existing = financeDao.getRecurringRuleById(id) ?: return false
        return financeDao.updateRecurringRule(existing.copy(status = status.key)) > 0
    }

    override suspend fun deleteRecurringRule(id: Long): Boolean =
        financeDao.deleteRecurringRuleById(id) > 0

    override suspend fun processDueRecurringRules(upToDate: LocalDate): Int {
        val now = nowEpochMillis()
        val zone = zoneIdProvider()
        return database.withTransaction {
            val dueRules = financeDao.getDueActiveGenuineRules(upToDate.toEpochDay())
            var generatedCount = 0
            for (entity in dueRules) {
                val rule = entity.toDomain()
                val advance = RecurringScheduleCalculator.calculateDueOccurrences(rule, upToDate)
                for (occDate in advance.dueDates) {
                    val occDay = occDate.toEpochDay()
                    val occMillis = occDate.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                    val inserted = financeDao.insertTransactionIgnoreDuplicate(
                        TransactionEntity(
                            type = rule.type.key,
                            amountMinor = rule.amountMinor,
                            currencyCode = rule.currencyCode,
                            categoryId = rule.categoryId,
                            merchant = rule.title,
                            note = "Recurring (${rule.frequency.label.lowercase()})",
                            paymentMethod = rule.paymentMethod,
                            accountLast4 = "",
                            occurredDateEpochDay = occDay,
                            occurredAtEpochMillis = occMillis,
                            recurringRuleId = rule.id,
                            recurringOccurrenceDay = occDay,
                            createdAtEpochMillis = now
                        )
                    )
                    if (inserted != -1L) generatedCount++
                }
                val newStatus = if (advance.shouldMarkCompleted) {
                    RecurringStatus.CANCELLED.key
                } else {
                    entity.status
                }
                financeDao.updateRecurringRule(
                    entity.copy(
                        nextOccurrenceEpochDay = advance.nextOccurrenceDate.toEpochDay(),
                        status = newStatus
                    )
                )
            }
            generatedCount
        }
    }

    override suspend fun createSavingsGoal(draft: SavingsGoalDraft): Long {
        require(draft.name.isNotBlank()) { "Goal name is required." }
        require(draft.targetMinor > 0L) { "Target must be positive." }
        return financeDao.insertSavingsGoal(
            SavingsGoalEntity(
                name = draft.name.trim(),
                description = draft.description.trim(),
                targetMinor = draft.targetMinor,
                currencyCode = draft.currencyCode,
                targetDateEpochDay = draft.targetDate?.toEpochDay(),
                iconKey = draft.iconKey,
                colorKey = draft.colorKey,
                status = com.habitvault.app.domain.finance.SavingsGoalStatus.ACTIVE.key,
                createdAtEpochMillis = nowEpochMillis()
            )
        )
    }

    override suspend fun updateSavingsGoal(id: Long, draft: SavingsGoalDraft): Boolean {
        require(draft.name.isNotBlank()) { "Goal name is required." }
        require(draft.targetMinor > 0L) { "Target must be positive." }
        val existing = financeDao.getSavingsGoalById(id) ?: return false
        return financeDao.updateSavingsGoal(
            existing.copy(
                name = draft.name.trim(),
                description = draft.description.trim(),
                targetMinor = draft.targetMinor,
                currencyCode = draft.currencyCode,
                targetDateEpochDay = draft.targetDate?.toEpochDay(),
                iconKey = draft.iconKey,
                colorKey = draft.colorKey
            )
        ) > 0
    }

    override suspend fun setSavingsGoalStatus(
        id: Long,
        status: com.habitvault.app.domain.finance.SavingsGoalStatus
    ): Boolean {
        val goal = financeDao.getSavingsGoalById(id) ?: return false
        return financeDao.updateSavingsGoal(
            goal.copy(
                status = status.key,
                isArchived = status == com.habitvault.app.domain.finance.SavingsGoalStatus.ARCHIVED
            )
        ) > 0
    }

    override suspend fun setSavingsGoalArchived(id: Long, archived: Boolean): Boolean =
        setSavingsGoalStatus(
            id,
            if (archived) com.habitvault.app.domain.finance.SavingsGoalStatus.ARCHIVED
            else com.habitvault.app.domain.finance.SavingsGoalStatus.ACTIVE
        )

    override suspend fun updateContribution(id: Long, amountMinor: Long, note: String): Boolean {
        require(amountMinor > 0L) { "Amount must be positive." }
        val existing = financeDao.getSavingsContributionById(id) ?: return false
        return financeDao.updateSavingsContribution(
            existing.copy(amountMinor = amountMinor, note = note.trim())
        ) > 0
    }

    override suspend fun reverseContribution(id: Long): Boolean =
        financeDao.deleteSavingsContributionById(id) > 0

    override suspend fun deleteSavingsGoal(id: Long): Boolean =
        financeDao.deleteSavingsGoalById(id) > 0

    override suspend fun addManualContribution(
        goalId: Long,
        type: SavingsContributionType,
        amountMinor: Long,
        date: LocalDate,
        note: String
    ): Long {
        require(amountMinor > 0L) { "Amount must be positive." }
        return financeDao.insertSavingsContribution(
            SavingsContributionEntity(
                goalId = goalId,
                type = type.key,
                amountMinor = amountMinor,
                dateEpochDay = date.toEpochDay(),
                note = note.trim(),
                status = ContributionStatus.CONFIRMED.key,
                createdAtEpochMillis = nowEpochMillis()
            )
        )
    }

    override suspend fun confirmPendingReward(contributionId: Long): Boolean =
        financeDao.updateContributionStatus(contributionId, ContributionStatus.CONFIRMED.key) > 0

    override suspend fun dismissPendingReward(contributionId: Long): Boolean =
        financeDao.deleteSavingsContributionById(contributionId) > 0

    override suspend fun createHabitSavingsRule(draft: HabitSavingsRuleDraft): Long {
        require(draft.amountMinor > 0L) { "Reward amount must be positive." }
        return financeDao.insertHabitSavingsRule(
            HabitSavingsRuleEntity(
                habitId = draft.habitId,
                goalId = draft.goalId,
                triggerType = draft.triggerType.key,
                amountMinor = draft.amountMinor,
                currencyCode = draft.currencyCode,
                requiresConfirmation = draft.requiresConfirmation,
                isEnabled = true
            )
        )
    }

    override suspend fun setHabitSavingsRuleEnabled(id: Long, enabled: Boolean): Boolean =
        financeDao.setHabitSavingsRuleEnabled(id, enabled) > 0

    override suspend fun deleteHabitSavingsRule(id: Long): Boolean =
        financeDao.deleteHabitSavingsRuleById(id) > 0

    override suspend fun evaluateHabitSavingsRules(habitId: Long, date: LocalDate): Int {
        val now = nowEpochMillis()
        return database.withTransaction {
            val habit = habitDao.getById(habitId) ?: return@withTransaction 0
            if (habit.isArchived || habit.isDemo) return@withTransaction 0
            val rules = financeDao.getEnabledRulesForHabit(habitId)
            if (rules.isEmpty()) return@withTransaction 0

            val weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weekEnd = weekStart.plusDays(6)
            var created = 0

            for (rule in rules) {
                val trigger = HabitSavingsTriggerType.fromKey(rule.triggerType)
                val (qualifies, dedupEpochDay, note) = when (trigger) {
                    HabitSavingsTriggerType.DAILY_COMPLETION -> {
                        val done = completionLogDao.exists(habitId, date.toEpochDay())
                        Triple(done, date.toEpochDay(), "Reward: ${habit.name}")
                    }
                    HabitSavingsTriggerType.WEEKLY_TARGET -> {
                        val logs = completionLogDao.getLogsForHabit(habitId)
                        val count = logs.count { log ->
                            val d = LocalDate.ofEpochDay(log.dateEpochDay)
                            !d.isBefore(weekStart) && !d.isAfter(weekEnd)
                        }
                        val target = habit.weeklyTargetCount.coerceAtLeast(1)
                        // Use weekStart epochDay so each weekly target can reward at most once per week.
                        Triple(
                            count >= target,
                            weekStart.toEpochDay(),
                            "Weekly target: ${habit.name}"
                        )
                    }
                }
                if (!qualifies) continue
                val status = if (rule.requiresConfirmation) {
                    ContributionStatus.PENDING.key
                } else {
                    ContributionStatus.CONFIRMED.key
                }
                val inserted = financeDao.insertSavingsContributionIgnoreDuplicate(
                    SavingsContributionEntity(
                        goalId = rule.goalId,
                        type = SavingsContributionType.HABIT_REWARD.key,
                        amountMinor = rule.amountMinor,
                        currencyCode = rule.currencyCode,
                        dateEpochDay = dedupEpochDay,
                        note = note,
                        sourceHabitId = habitId,
                        sourceRuleId = rule.id,
                        status = status,
                        createdAtEpochMillis = now
                    )
                )
                if (inserted != -1L) created++
            }
            created
        }
    }
}
