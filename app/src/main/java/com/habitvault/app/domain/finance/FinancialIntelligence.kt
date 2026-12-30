package com.habitvault.app.domain.finance

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class MerchantSpendItem(
    val merchant: String,
    val netSpendMinor: Long,
    val transactionCount: Int
)

data class DailySpendPoint(
    val date: LocalDate,
    val netSpendMinor: Long
)

data class WeeklySpendPoint(
    val weekStart: LocalDate,
    val label: String,
    val netSpendMinor: Long
)

data class MonthComparison(
    val currentMonth: YearMonth,
    val previousMonth: YearMonth,
    val currentIncomeMinor: Long,
    val previousIncomeMinor: Long,
    val currentExpenseMinor: Long,
    val previousExpenseMinor: Long,
    val expenseDeltaMinor: Long,
    val expenseDeltaPercent: Int?,
    val incomeDeltaMinor: Long,
    val incomeDeltaPercent: Int?
)

data class UpcomingRecurringItem(
    val rule: RecurringRule,
    val dueDate: LocalDate,
    val daysUntilDue: Long,
    val isOverdue: Boolean
)

data class RecurringOverviewSummary(
    val activeMonthlyExpenseMinor: Long,
    val activeMonthlyIncomeMinor: Long,
    val activeCount: Int,
    val pausedCount: Int,
    val overdueItems: List<UpcomingRecurringItem>,
    val upcoming30Days: List<UpcomingRecurringItem>
)

data class SpendingIntelligenceReport(
    val totalIncomeMinor: Long,
    val totalNetExpenseMinor: Long,
    val averageDailyExpenseMinor: Long,
    val topCategories: List<CategorySpendSlice>,
    val topMerchants: List<MerchantSpendItem>,
    val largestTransactions: List<FinanceTransaction>,
    val dailyTrend: List<DailySpendPoint>,
    val weeklyTrend: List<WeeklySpendPoint>,
    val monthComparison: MonthComparison?
)

object SpendingIntelligenceCalculator {

    fun buildReport(
        transactions: List<FinanceTransaction>,
        categories: List<FinanceCategory>,
        startDate: LocalDate,
        endDate: LocalDate,
        categoryFilterId: Long? = null,
        comparisonMonth: YearMonth? = null
    ): SpendingIntelligenceReport {
        val catMap = categories.associateBy { it.id }
        val filtered = transactions.filter { tx ->
            !tx.occurredDate.isBefore(startDate) &&
                !tx.occurredDate.isAfter(endDate) &&
                (categoryFilterId == null || tx.categoryId == categoryFilterId)
        }

        var income = 0L
        var grossExp = 0L
        var refund = 0L
        val catGross = mutableMapOf<Long?, Long>()
        val catRefund = mutableMapOf<Long?, Long>()
        val merchGross = mutableMapOf<String, Pair<Long, Int>>()
        val merchRefund = mutableMapOf<String, Long>()
        val dailyGross = mutableMapOf<LocalDate, Long>()
        val dailyRefund = mutableMapOf<LocalDate, Long>()

        for (tx in filtered) {
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amountMinor
                TransactionType.EXPENSE -> {
                    grossExp += tx.amountMinor
                    catGross[tx.categoryId] = (catGross[tx.categoryId] ?: 0L) + tx.amountMinor
                    val mKey = tx.merchant.trim().ifBlank { "General" }
                    val prev = merchGross[mKey] ?: (0L to 0)
                    merchGross[mKey] = (prev.first + tx.amountMinor) to (prev.second + 1)
                    dailyGross[tx.occurredDate] = (dailyGross[tx.occurredDate] ?: 0L) + tx.amountMinor
                }
                TransactionType.REFUND -> {
                    refund += tx.amountMinor
                    catRefund[tx.categoryId] = (catRefund[tx.categoryId] ?: 0L) + tx.amountMinor
                    val mKey = tx.merchant.trim().ifBlank { "General" }
                    merchRefund[mKey] = (merchRefund[mKey] ?: 0L) + tx.amountMinor
                    dailyRefund[tx.occurredDate] = (dailyRefund[tx.occurredDate] ?: 0L) + tx.amountMinor
                }
                TransactionType.TRANSFER -> Unit
            }
        }

        val netExpense = (grossExp - refund).coerceAtLeast(0L)
        val dayCount = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0L) + 1L
        val avgDaily = netExpense / dayCount

        val topCategories = catGross.entries.mapNotNull { (catId, gross) ->
            val net = (gross - (catRefund[catId] ?: 0L)).coerceAtLeast(0L)
            if (net <= 0L) null
            else CategorySpendSlice(
                categoryId = catId,
                categoryName = catId?.let { catMap[it]?.name } ?: "Uncategorized",
                colorKey = catId?.let { catMap[it]?.colorKey } ?: "slate",
                netSpendMinor = net
            )
        }.sortedByDescending { it.netSpendMinor }

        val topMerchants = merchGross.entries.mapNotNull { (merchant, pair) ->
            val net = (pair.first - (merchRefund[merchant] ?: 0L)).coerceAtLeast(0L)
            if (net <= 0L) null
            else MerchantSpendItem(merchant, net, pair.second)
        }.sortedByDescending { it.netSpendMinor }.take(8)

        val largest = filtered
            .filter { it.type == TransactionType.EXPENSE }
            .sortedByDescending { it.amountMinor }
            .take(5)

        val allDates = (dailyGross.keys + dailyRefund.keys).sorted()
        val dailyTrend = allDates.map { d ->
            DailySpendPoint(d, ((dailyGross[d] ?: 0L) - (dailyRefund[d] ?: 0L)).coerceAtLeast(0L))
        }

        val weeklyBuckets = mutableMapOf<LocalDate, Long>()
        for (pt in dailyTrend) {
            val ws = pt.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            weeklyBuckets[ws] = (weeklyBuckets[ws] ?: 0L) + pt.netSpendMinor
        }
        val weeklyTrend = weeklyBuckets.entries
            .sortedBy { it.key }
            .map { (ws, total) ->
                WeeklySpendPoint(ws, "${ws.dayOfMonth}/${ws.monthValue}", total)
            }

        val comparison = comparisonMonth?.let { cur ->
            compareMonths(cur, transactions)
        }

        return SpendingIntelligenceReport(
            totalIncomeMinor = income,
            totalNetExpenseMinor = netExpense,
            averageDailyExpenseMinor = avgDaily,
            topCategories = topCategories,
            topMerchants = topMerchants,
            largestTransactions = largest,
            dailyTrend = dailyTrend,
            weeklyTrend = weeklyTrend,
            monthComparison = comparison
        )
    }

    fun compareMonths(
        currentMonth: YearMonth,
        transactions: List<FinanceTransaction>
    ): MonthComparison {
        val prevMonth = currentMonth.minusMonths(1)
        val (curInc, curExp) = monthTotals(currentMonth, transactions)
        val (prevInc, prevExp) = monthTotals(prevMonth, transactions)
        val expDelta = curExp - prevExp
        val incDelta = curInc - prevInc
        return MonthComparison(
            currentMonth = currentMonth,
            previousMonth = prevMonth,
            currentIncomeMinor = curInc,
            previousIncomeMinor = prevInc,
            currentExpenseMinor = curExp,
            previousExpenseMinor = prevExp,
            expenseDeltaMinor = expDelta,
            expenseDeltaPercent = if (prevExp > 0L) ((expDelta * 100L) / prevExp).toInt() else null,
            incomeDeltaMinor = incDelta,
            incomeDeltaPercent = if (prevInc > 0L) ((incDelta * 100L) / prevInc).toInt() else null
        )
    }

    private fun monthTotals(ym: YearMonth, transactions: List<FinanceTransaction>): Pair<Long, Long> {
        var inc = 0L
        var exp = 0L
        var ref = 0L
        for (tx in transactions) {
            if (YearMonth.from(tx.occurredDate) != ym) continue
            when (tx.type) {
                TransactionType.INCOME -> inc += tx.amountMinor
                TransactionType.EXPENSE -> exp += tx.amountMinor
                TransactionType.REFUND -> ref += tx.amountMinor
                TransactionType.TRANSFER -> Unit
            }
        }
        return inc to (exp - ref).coerceAtLeast(0L)
    }

    fun buildRecurringOverview(
        rules: List<RecurringRule>,
        today: LocalDate
    ): RecurringOverviewSummary {
        var monthlyExp = 0L
        var monthlyInc = 0L
        var activeCount = 0
        var pausedCount = 0
        val overdue = mutableListOf<UpcomingRecurringItem>()
        val upcoming = mutableListOf<UpcomingRecurringItem>()

        for (rule in rules) {
            when (rule.status) {
                RecurringStatus.ACTIVE -> {
                    activeCount++
                    val monthlyEq = monthlyEquivalent(rule.amountMinor, rule.frequency, rule.intervalCount)
                    if (rule.type == FinanceCategoryType.EXPENSE) monthlyExp += monthlyEq
                    else monthlyInc += monthlyEq

                    val days = ChronoUnit.DAYS.between(today, rule.nextOccurrenceDate)
                    val item = UpcomingRecurringItem(rule, rule.nextOccurrenceDate, days, isOverdue = days < 0L)
                    if (days < 0L) overdue.add(item)
                    else if (days <= 30L) upcoming.add(item)
                }
                RecurringStatus.PAUSED -> pausedCount++
                RecurringStatus.CANCELLED -> Unit
            }
        }

        return RecurringOverviewSummary(
            activeMonthlyExpenseMinor = monthlyExp,
            activeMonthlyIncomeMinor = monthlyInc,
            activeCount = activeCount,
            pausedCount = pausedCount,
            overdueItems = overdue.sortedBy { it.dueDate },
            upcoming30Days = upcoming.sortedBy { it.dueDate }
        )
    }

    private fun monthlyEquivalent(amountMinor: Long, frequency: RecurringFrequency, interval: Int): Long {
        val safeInterval = interval.coerceAtLeast(1)
        return when (frequency) {
            RecurringFrequency.DAILY -> (amountMinor * 30L) / safeInterval
            RecurringFrequency.WEEKLY -> (amountMinor * 52L) / (12L * safeInterval)
            RecurringFrequency.MONTHLY -> amountMinor / safeInterval
            RecurringFrequency.YEARLY -> amountMinor / (12L * safeInterval)
        }
    }
}

object FinancialInsightsEngine {

    /**
     * Generates deterministic, offline-only insights grounded strictly in actual database values.
     * Avoids unsupported financial predictions and never uploads transaction details.
     */
    fun generate(
        currentMonth: YearMonth,
        today: LocalDate,
        transactions: List<FinanceTransaction>,
        categories: List<FinanceCategory>,
        budgets: List<Budget>,
        goals: List<SavingsGoalProgress>,
        recurringRules: List<RecurringRule>
    ): List<CombinedInsight> {
        val insights = mutableListOf<CombinedInsight>()
        val summary = FinanceAnalyticsCalculator.calculateMonthSummary(currentMonth, transactions, categories, budgets)
        val comparison = SpendingIntelligenceCalculator.compareMonths(currentMonth, transactions)
        val recurring = SpendingIntelligenceCalculator.buildRecurringOverview(recurringRules, today)

        // 1. Month-over-month spending delta
        if (comparison.previousExpenseMinor > 0L && comparison.currentExpenseMinor > 0L) {
            val pct = comparison.expenseDeltaPercent ?: 0
            if (pct >= 10) {
                insights.add(
                    CombinedInsight(
                        title = "Spending up ${pct}% vs last month",
                        message = "${MoneyFormatter.format(comparison.currentExpenseMinor)} this month vs ${MoneyFormatter.format(comparison.previousExpenseMinor)} in ${comparison.previousMonth}.",
                        tone = InsightTone.WARNING
                    )
                )
            } else if (pct <= -10) {
                insights.add(
                    CombinedInsight(
                        title = "Spending down ${-pct}% vs last month",
                        message = "You spent ${MoneyFormatter.format(-comparison.expenseDeltaMinor)} less than ${comparison.previousMonth}.",
                        tone = InsightTone.POSITIVE
                    )
                )
            }
        }

        // 2. Largest spending category
        summary.spendByCategory.firstOrNull()?.let { top ->
            val share = if (summary.netExpenseMinor > 0L) ((top.netSpendMinor * 100L) / summary.netExpenseMinor).toInt() else 0
            insights.add(
                CombinedInsight(
                    title = "Top category: ${top.categoryName}",
                    message = "${MoneyFormatter.format(top.netSpendMinor)} ($share% of monthly net expenses).",
                    tone = InsightTone.INFO
                )
            )
        }

        // 3. Budget alerts (deduplicated per budget ID)
        val allBudgets = listOfNotNull(summary.overallBudgetStatus) + summary.categoryBudgetStatuses
        val seenBudgetIds = mutableSetOf<Long>()
        allBudgets.forEach { status ->
            if (!seenBudgetIds.add(status.budget.id)) return@forEach
            if (status.isExceeded) {
                insights.add(
                    CombinedInsight(
                        title = "${status.categoryName} exceeded",
                        message = "Over limit by ${MoneyFormatter.format(status.exceededMinor)} (${status.percentUsed}% used).",
                        tone = InsightTone.WARNING
                    )
                )
            } else if (status.isAlertTriggered) {
                insights.add(
                    CombinedInsight(
                        title = "${status.categoryName} near limit",
                        message = "${status.percentUsed}% used; ${MoneyFormatter.format(status.remainingMinor)} remaining.",
                        tone = InsightTone.WARNING
                    )
                )
            }
        }

        // 4. Unusually large transaction (>= 2.5x average expense with >= 4 expenses in month)
        val monthExpenses = transactions.filter {
            YearMonth.from(it.occurredDate) == currentMonth && it.type == TransactionType.EXPENSE
        }
        if (monthExpenses.size >= 4) {
            val avgMinor = monthExpenses.sumOf { it.amountMinor } / monthExpenses.size
            val largest = monthExpenses.maxByOrNull { it.amountMinor }
            if (largest != null && avgMinor > 0L && largest.amountMinor * 2L >= avgMinor * 5L) {
                insights.add(
                    CombinedInsight(
                        title = "Unusually large expense",
                        message = "${largest.merchant.ifBlank { "Transaction" }} (${MoneyFormatter.format(largest.amountMinor)}) is well above your ${MoneyFormatter.format(avgMinor)} monthly average.",
                        tone = InsightTone.INFO
                    )
                )
            }
        }

        // 5. Upcoming recurring bills due within 7 days (or overdue)
        val dueSoon = recurring.overdueItems + recurring.upcoming30Days.filter { it.daysUntilDue <= 7L }
        if (dueSoon.isNotEmpty()) {
            val first = dueSoon.first()
            val timing = if (first.isOverdue) "overdue" else if (first.daysUntilDue == 0L) "due today" else "due in ${first.daysUntilDue}d"
            insights.add(
                CombinedInsight(
                    title = "${dueSoon.size} recurring payment(s) due soon",
                    message = "${first.rule.title} (${MoneyFormatter.format(first.rule.amountMinor)}) is $timing.",
                    tone = if (first.isOverdue) InsightTone.WARNING else InsightTone.INFO
                )
            )
        }

        // 6. Savings goal progress snapshot (factual only, no promises)
        goals.firstOrNull { it.goal.status == SavingsGoalStatus.ACTIVE }?.let { g ->
            val paceText = g.estimatedDaysToTarget?.let { " • ~${it}d at current historical pace (estimate)" }.orEmpty()
            insights.add(
                CombinedInsight(
                    title = "Goal: ${g.goal.name} (${g.percentComplete}%)",
                    message = "${MoneyFormatter.format(g.confirmedSavedMinor)} of ${MoneyFormatter.format(g.goal.targetMinor)} confirmed$paceText.",
                    tone = if (g.percentComplete >= 100) InsightTone.POSITIVE else InsightTone.INFO
                )
            )
        }

        if (insights.isEmpty()) {
            insights.add(
                CombinedInsight(
                    title = "Start tracking to unlock insights",
                    message = "Add confirmed income, expenses, budgets, or savings goals to generate offline insights from your actual data.",
                    tone = InsightTone.INFO
                )
            )
        }
        return insights
    }
}
