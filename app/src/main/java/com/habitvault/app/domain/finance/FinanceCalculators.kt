package com.habitvault.app.domain.finance

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

data class RecurringAdvanceResult(
    val dueDates: List<LocalDate>,
    val nextOccurrenceDate: LocalDate,
    val shouldMarkCompleted: Boolean
)

object RecurringScheduleCalculator {
    private const val MAX_CATCHUP_OCCURRENCES = 366

    /**
     * Advances [current] by one rule interval while preserving the anchor day-of-month from
     * [startDate] (clamping Jan 31 -> Feb 28/29 -> Mar 31 cleanly).
     */
    fun nextOccurrenceAfter(
        current: LocalDate,
        startDate: LocalDate,
        frequency: RecurringFrequency,
        intervalCount: Int
    ): LocalDate {
        val step = intervalCount.coerceAtLeast(1).toLong()
        return when (frequency) {
            RecurringFrequency.DAILY -> current.plusDays(step)
            RecurringFrequency.WEEKLY -> current.plusWeeks(step)
            RecurringFrequency.MONTHLY -> {
                val targetMonth = YearMonth.from(current).plusMonths(step)
                val day = minOf(startDate.dayOfMonth, targetMonth.lengthOfMonth())
                targetMonth.atDay(day)
            }
            RecurringFrequency.YEARLY -> {
                val targetYear = current.year + step.toInt()
                val targetMonth = YearMonth.of(targetYear, startDate.monthValue)
                val day = minOf(startDate.dayOfMonth, targetMonth.lengthOfMonth())
                targetMonth.atDay(day)
            }
        }
    }

    fun calculateDueOccurrences(
        rule: RecurringRule,
        upToDate: LocalDate
    ): RecurringAdvanceResult {
        if (rule.status != RecurringStatus.ACTIVE) {
            return RecurringAdvanceResult(emptyList(), rule.nextOccurrenceDate, false)
        }
        val effectiveEnd = rule.endDate?.let { if (it.isBefore(upToDate)) it else upToDate } ?: upToDate
        val due = mutableListOf<LocalDate>()
        var cursor = rule.nextOccurrenceDate
        var iterations = 0
        while (!cursor.isAfter(effectiveEnd) && iterations < MAX_CATCHUP_OCCURRENCES) {
            due.add(cursor)
            cursor = nextOccurrenceAfter(cursor, rule.startDate, rule.frequency, rule.intervalCount)
            iterations++
        }
        val pastEnd = rule.endDate != null && cursor.isAfter(rule.endDate)
        return RecurringAdvanceResult(
            dueDates = due,
            nextOccurrenceDate = cursor,
            shouldMarkCompleted = pastEnd
        )
    }
}

object FinanceAnalyticsCalculator {

    fun calculateMonthSummary(
        yearMonth: YearMonth,
        transactions: List<FinanceTransaction>,
        categories: List<FinanceCategory>,
        budgets: List<Budget>
    ): FinanceMonthSummary {
        val monthTx = transactions.filter { YearMonth.from(it.occurredDate) == yearMonth }
        val categoryMap = categories.associateBy { it.id }

        var incomeMinor = 0L
        var grossExpenseMinor = 0L
        var refundMinor = 0L
        var transferMinor = 0L
        val grossExpenseByCat = mutableMapOf<Long?, Long>()
        val refundByCat = mutableMapOf<Long?, Long>()

        for (tx in monthTx) {
            when (tx.type) {
                TransactionType.INCOME -> incomeMinor += tx.amountMinor
                TransactionType.EXPENSE -> {
                    grossExpenseMinor += tx.amountMinor
                    grossExpenseByCat[tx.categoryId] = (grossExpenseByCat[tx.categoryId] ?: 0L) + tx.amountMinor
                }
                TransactionType.REFUND -> {
                    refundMinor += tx.amountMinor
                    refundByCat[tx.categoryId] = (refundByCat[tx.categoryId] ?: 0L) + tx.amountMinor
                }
                // Transfers are strictly excluded from income, expenses, and budgets.
                TransactionType.TRANSFER -> transferMinor += tx.amountMinor
            }
        }

        val netExpenseMinor = (grossExpenseMinor - refundMinor).coerceAtLeast(0L)
        val netCashflowMinor = incomeMinor - netExpenseMinor
        val savingsRatePercent = if (incomeMinor > 0L) {
            ((netCashflowMinor * 100L) / incomeMinor).toInt().coerceIn(-999, 100)
        } else {
            null
        }

        val netByCategory = mutableMapOf<Long?, Long>()
        for ((catId, gross) in grossExpenseByCat) {
            val net = (gross - (refundByCat[catId] ?: 0L)).coerceAtLeast(0L)
            if (net > 0L) {
                netByCategory[catId] = net
            }
        }

        val spendByCategory = netByCategory.entries
            .map { (catId, amount) ->
                val cat = catId?.let { categoryMap[it] }
                CategorySpendSlice(
                    categoryId = catId,
                    categoryName = cat?.name ?: "Uncategorized",
                    colorKey = cat?.colorKey ?: "slate",
                    netSpendMinor = amount
                )
            }
            .sortedByDescending { it.netSpendMinor }

        val monthBudgets = budgets.filter { it.yearMonth == yearMonth }
        val overallBudget = monthBudgets.firstOrNull { it.categoryId == null }
        val overallStatus = overallBudget?.let {
            computeBudgetStatus(it, "Overall Monthly Budget", netExpenseMinor)
        }

        val categoryStatuses = monthBudgets
            .filter { it.categoryId != null }
            .map { budget ->
                val catName = categoryMap[budget.categoryId]?.name ?: "Category"
                val spent = ((grossExpenseByCat[budget.categoryId] ?: 0L) -
                    (refundByCat[budget.categoryId] ?: 0L)).coerceAtLeast(0L)
                computeBudgetStatus(budget, catName, spent)
            }
            .sortedByDescending { it.percentUsed }

        return FinanceMonthSummary(
            yearMonth = yearMonth,
            incomeMinor = incomeMinor,
            grossExpenseMinor = grossExpenseMinor,
            refundMinor = refundMinor,
            netExpenseMinor = netExpenseMinor,
            transferMinor = transferMinor,
            netCashflowMinor = netCashflowMinor,
            savingsRatePercent = savingsRatePercent,
            overallBudgetStatus = overallStatus,
            categoryBudgetStatuses = categoryStatuses,
            spendByCategory = spendByCategory
        )
    }

    fun computeBudgetStatus(
        budget: Budget,
        categoryName: String,
        spentMinor: Long
    ): BudgetStatus {
        val safeSpent = spentMinor.coerceAtLeast(0L)
        val remaining = (budget.limitMinor - safeSpent).coerceAtLeast(0L)
        val exceeded = (safeSpent - budget.limitMinor).coerceAtLeast(0L)
        val percent = if (budget.limitMinor > 0L) {
            ((safeSpent * 100L) / budget.limitMinor).toInt()
        } else {
            0
        }
        return BudgetStatus(
            budget = budget,
            categoryName = categoryName,
            spentMinor = safeSpent,
            remainingMinor = remaining,
            exceededMinor = exceeded,
            percentUsed = percent,
            isAlertTriggered = percent >= budget.alertThresholdPercent && exceeded == 0L,
            isExceeded = exceeded > 0L
        )
    }

    fun calculateSixMonthTrend(
        anchorMonth: YearMonth,
        transactions: List<FinanceTransaction>
    ): List<MonthlyCashflowPoint> {
        return (5 downTo 0).map { offset ->
            val ym = anchorMonth.minusMonths(offset.toLong())
            val monthTx = transactions.filter { YearMonth.from(it.occurredDate) == ym }
            var income = 0L
            var grossExpense = 0L
            var refund = 0L
            for (tx in monthTx) {
                when (tx.type) {
                    TransactionType.INCOME -> income += tx.amountMinor
                    TransactionType.EXPENSE -> grossExpense += tx.amountMinor
                    TransactionType.REFUND -> refund += tx.amountMinor
                    TransactionType.TRANSFER -> Unit
                }
            }
            MonthlyCashflowPoint(
                yearMonth = ym,
                label = ym.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                incomeMinor = income,
                netExpenseMinor = (grossExpense - refund).coerceAtLeast(0L)
            )
        }
    }

    fun calculateGoalProgress(
        goals: List<SavingsGoal>,
        contributions: List<SavingsContribution>
    ): List<SavingsGoalProgress> {
        val byGoal = contributions.groupBy { it.goalId }
        return goals.map { goal ->
            val items = byGoal[goal.id].orEmpty()
            var confirmed = 0L
            var pending = 0L
            var habitRewards = 0L
            for (c in items) {
                when {
                    c.status == ContributionStatus.PENDING -> pending += c.amountMinor
                    c.type == SavingsContributionType.WITHDRAWAL -> confirmed -= c.amountMinor
                    c.type == SavingsContributionType.HABIT_REWARD -> {
                        confirmed += c.amountMinor
                        habitRewards += c.amountMinor
                    }
                    else -> confirmed += c.amountMinor
                }
            }
            val safeConfirmed = confirmed.coerceAtLeast(0L)
            val fraction = if (goal.targetMinor > 0L) {
                (safeConfirmed.toFloat() / goal.targetMinor.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val confirmedDates = items
                .filter { it.status == ContributionStatus.CONFIRMED }
                .map { it.date }
            val minD = confirmedDates.minOrNull()
            val maxD = confirmedDates.maxOrNull()
            val estimatedDays: Int? = if (
                safeConfirmed >= goal.targetMinor ||
                minD == null ||
                maxD == null ||
                minD == maxD
            ) {
                null
            } else {
                val spanDays = (maxD.toEpochDay() - minD.toEpochDay()).coerceAtLeast(1L)
                val dailyPaceMinor = safeConfirmed / spanDays
                val remainingMinor = (goal.targetMinor - safeConfirmed).coerceAtLeast(0L)
                if (dailyPaceMinor > 0L) {
                    (remainingMinor / dailyPaceMinor).coerceAtMost(3650L).toInt()
                } else null
            }
            SavingsGoalProgress(
                goal = goal,
                confirmedSavedMinor = safeConfirmed,
                pendingMinor = pending,
                habitRewardMinor = habitRewards,
                progressFraction = fraction,
                percentComplete = (fraction * 100f).toInt(),
                contributions = items.sortedByDescending { it.date },
                estimatedDaysToTarget = estimatedDays
            )
        }
    }

    fun buildOverview(
        anchorMonth: YearMonth,
        transactions: List<FinanceTransaction>,
        categories: List<FinanceCategory>,
        budgets: List<Budget>,
        goals: List<SavingsGoal>,
        contributions: List<SavingsContribution>
    ): FinanceOverview {
        val monthSummary = calculateMonthSummary(anchorMonth, transactions, categories, budgets)
        val trend = calculateSixMonthTrend(anchorMonth, transactions)
        val goalProgress = calculateGoalProgress(goals, contributions)
        val confirmedTotal = goalProgress.sumOf { it.confirmedSavedMinor }
        val habitRewardTotal = goalProgress.sumOf { it.habitRewardMinor }
        val pendingItems = contributions.filter { it.status == ContributionStatus.PENDING }
        return FinanceOverview(
            monthSummary = monthSummary,
            totalConfirmedSavingsMinor = confirmedTotal,
            totalHabitRewardSavingsMinor = habitRewardTotal,
            pendingHabitRewardCount = pendingItems.size,
            pendingHabitRewardMinor = pendingItems.sumOf { it.amountMinor },
            sixMonthTrend = trend,
            goalProgressList = goalProgress
        )
    }

    fun buildCombinedInsights(
        habitConsistencyPercent: Int?,
        bestCurrentStreak: Int,
        financeOverview: FinanceOverview
    ): List<CombinedInsight> {
        val insights = mutableListOf<CombinedInsight>()
        val summary = financeOverview.monthSummary

        if (summary.overallBudgetStatus?.isExceeded == true) {
            val status = summary.overallBudgetStatus
            insights.add(
                CombinedInsight(
                    title = "Monthly budget exceeded",
                    message = "Spending is ${MoneyFormatter.format(status.exceededMinor)} above your monthly limit.",
                    tone = InsightTone.WARNING
                )
            )
        } else if (summary.overallBudgetStatus?.isAlertTriggered == true) {
            val status = summary.overallBudgetStatus
            insights.add(
                CombinedInsight(
                    title = "Approaching budget limit",
                    message = "You have used ${status.percentUsed}% of your monthly budget with ${MoneyFormatter.format(status.remainingMinor)} left.",
                    tone = InsightTone.WARNING
                )
            )
        }

        if (financeOverview.pendingHabitRewardCount > 0) {
            insights.add(
                CombinedInsight(
                    title = "Habit rewards awaiting approval",
                    message = "${financeOverview.pendingHabitRewardCount} reward(s) totaling ${MoneyFormatter.format(financeOverview.pendingHabitRewardMinor)} are ready to confirm in Money Vault.",
                    tone = InsightTone.INFO
                )
            )
        }

        if (financeOverview.totalHabitRewardSavingsMinor > 0L) {
            insights.add(
                CombinedInsight(
                    title = "Habits powering savings",
                    message = "Your completed habits have contributed ${MoneyFormatter.format(financeOverview.totalHabitRewardSavingsMinor)} to savings goals.",
                    tone = InsightTone.POSITIVE
                )
            )
        }

        val savingsRate = summary.savingsRatePercent
        if (habitConsistencyPercent != null && savingsRate != null) {
            val msg = when {
                habitConsistencyPercent >= 70 && savingsRate >= 20 ->
                    "Strong alignment: ${habitConsistencyPercent}% habit consistency alongside a ${savingsRate}% savings rate."
                habitConsistencyPercent >= 70 && savingsRate < 20 ->
                    "Habits are consistent (${habitConsistencyPercent}%), while your savings rate is ${savingsRate}%. Consider linking a habit-reward rule."
                savingsRate >= 20 ->
                    "Solid ${savingsRate}% savings rate! Lifting habit consistency from ${habitConsistencyPercent}% can build lasting momentum."
                else ->
                    "Current rhythm: ${habitConsistencyPercent}% habit consistency and ${savingsRate}% savings rate. Small daily wins compound both."
            }
            insights.add(
                CombinedInsight(
                    title = "Habit & money rhythm",
                    message = msg,
                    tone = if (habitConsistencyPercent >= 70 && savingsRate >= 20) InsightTone.POSITIVE else InsightTone.INFO
                )
            )
        } else if (bestCurrentStreak >= 3) {
            insights.add(
                CombinedInsight(
                    title = "Momentum active",
                    message = "Best current streak is $bestCurrentStreak days. Link it to a savings goal to reinforce consistency.",
                    tone = InsightTone.POSITIVE
                )
            )
        }

        if (insights.isEmpty()) {
            insights.add(
                CombinedInsight(
                    title = "Ready for your first insight",
                    message = "Log transactions, set a monthly budget, or complete habits to unlock combined habit & finance insights.",
                    tone = InsightTone.INFO
                )
            )
        }
        return insights
    }
}
