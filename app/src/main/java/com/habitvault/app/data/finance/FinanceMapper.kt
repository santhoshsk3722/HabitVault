package com.habitvault.app.data.finance

import com.habitvault.app.data.local.entity.BudgetEntity
import com.habitvault.app.data.local.entity.FinanceCategoryEntity
import com.habitvault.app.data.local.entity.HabitSavingsRuleEntity
import com.habitvault.app.data.local.entity.RecurringRuleEntity
import com.habitvault.app.data.local.entity.SavingsContributionEntity
import com.habitvault.app.data.local.entity.SavingsGoalEntity
import com.habitvault.app.data.local.entity.TransactionEntity
import com.habitvault.app.domain.finance.Budget
import com.habitvault.app.domain.finance.ContributionStatus
import com.habitvault.app.domain.finance.FinanceCategory
import com.habitvault.app.domain.finance.FinanceCategoryType
import com.habitvault.app.domain.finance.FinanceTransaction
import com.habitvault.app.domain.finance.HabitSavingsRule
import com.habitvault.app.domain.finance.HabitSavingsTriggerType
import com.habitvault.app.domain.finance.RecurringFrequency
import com.habitvault.app.domain.finance.RecurringRule
import com.habitvault.app.domain.finance.RecurringStatus
import com.habitvault.app.domain.finance.SavingsContribution
import com.habitvault.app.domain.finance.SavingsContributionType
import com.habitvault.app.domain.finance.SavingsGoal
import com.habitvault.app.domain.finance.TransactionType
import java.time.LocalDate
import java.time.YearMonth

fun FinanceCategoryEntity.toDomain(): FinanceCategory = FinanceCategory(
    id = id,
    name = name,
    type = FinanceCategoryType.fromKey(type),
    iconKey = iconKey,
    colorKey = colorKey,
    sortOrder = sortOrder,
    isDemo = isDemo
)

fun TransactionEntity.toDomain(): FinanceTransaction = FinanceTransaction(
    id = id,
    type = TransactionType.fromKey(type),
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    categoryId = categoryId,
    merchant = merchant,
    note = note,
    paymentMethod = paymentMethod,
    accountLast4 = accountLast4,
    occurredDate = LocalDate.ofEpochDay(occurredDateEpochDay),
    occurredAtEpochMillis = occurredAtEpochMillis,
    recurringRuleId = recurringRuleId,
    recurringOccurrenceDay = recurringOccurrenceDay,
    createdAtEpochMillis = createdAtEpochMillis,
    isDemo = isDemo
)

fun RecurringRuleEntity.toDomain(): RecurringRule = RecurringRule(
    id = id,
    type = FinanceCategoryType.fromKey(type),
    title = title,
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    categoryId = categoryId,
    paymentMethod = paymentMethod,
    frequency = RecurringFrequency.fromKey(frequency),
    intervalCount = intervalCount,
    startDate = LocalDate.ofEpochDay(startDateEpochDay),
    nextOccurrenceDate = LocalDate.ofEpochDay(nextOccurrenceEpochDay),
    endDate = endDateEpochDay?.let { LocalDate.ofEpochDay(it) },
    status = RecurringStatus.fromKey(status),
    createdAtEpochMillis = createdAtEpochMillis,
    isDemo = isDemo
)

fun BudgetEntity.toDomain(): Budget = Budget(
    id = id,
    yearMonth = YearMonth.parse(yearMonth),
    categoryId = categoryId,
    limitMinor = limitMinor,
    currencyCode = currencyCode,
    alertThresholdPercent = alertThresholdPercent,
    rolloverEnabled = rolloverEnabled,
    isDemo = isDemo
)

fun SavingsGoalEntity.toDomain(): SavingsGoal = SavingsGoal(
    id = id,
    name = name,
    description = description,
    targetMinor = targetMinor,
    currencyCode = currencyCode,
    targetDate = targetDateEpochDay?.let { LocalDate.ofEpochDay(it) },
    iconKey = iconKey,
    colorKey = colorKey,
    status = com.habitvault.app.domain.finance.SavingsGoalStatus.fromKey(status),
    isArchived = isArchived,
    createdAtEpochMillis = createdAtEpochMillis,
    isDemo = isDemo
)

fun SavingsContributionEntity.toDomain(): SavingsContribution = SavingsContribution(
    id = id,
    goalId = goalId,
    type = SavingsContributionType.fromKey(type),
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    date = LocalDate.ofEpochDay(dateEpochDay),
    note = note,
    sourceHabitId = sourceHabitId,
    sourceRuleId = sourceRuleId,
    status = ContributionStatus.fromKey(status),
    createdAtEpochMillis = createdAtEpochMillis,
    isDemo = isDemo
)

fun HabitSavingsRuleEntity.toDomain(): HabitSavingsRule = HabitSavingsRule(
    id = id,
    habitId = habitId,
    goalId = goalId,
    triggerType = HabitSavingsTriggerType.fromKey(triggerType),
    amountMinor = amountMinor,
    currencyCode = currencyCode,
    requiresConfirmation = requiresConfirmation,
    isEnabled = isEnabled,
    isDemo = isDemo
)
