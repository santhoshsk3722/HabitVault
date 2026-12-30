package com.habitvault.app.data.demo

import androidx.room.withTransaction
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.BudgetEntity
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import com.habitvault.app.data.local.entity.HabitRoutineEntity
import com.habitvault.app.data.local.entity.HabitSavingsRuleEntity
import com.habitvault.app.data.local.entity.PendingTransactionEntity
import com.habitvault.app.data.local.entity.RecurringRuleEntity
import com.habitvault.app.data.local.entity.SavingsContributionEntity
import com.habitvault.app.data.local.entity.SavingsGoalEntity
import com.habitvault.app.data.local.entity.TransactionEntity
import java.time.YearMonth
import com.habitvault.app.domain.model.HabitFrequencyType
import com.habitvault.app.domain.model.HabitTrackingType
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

data class DemoDataStatus(
    val isLoaded: Boolean = false,
    val demoHabitCount: Int = 0,
    val demoRoutineCount: Int = 0,
    val demoCompletionLogCount: Int = 0,
    val demoProgressEntryCount: Int = 0,
    val demoTransactionCount: Int = 0,
    val demoSavingsGoalCount: Int = 0
)

data class DemoOperationResult(
    val status: DemoDataStatus,
    val message: String
)

/**
 * Manages temporary, isolated, deterministic sample data for HabitVault.
 *
 * Guarantees:
 * - Every demo habit, routine, and demo-only category carries `is_demo = 1`.
 * - Completion logs and progress entries inherit ownership via FK `ON DELETE CASCADE` on `habits(id)`.
 * - Loading is idempotent and Mutex-guarded so concurrent taps never create duplicates.
 * - Demo habits never schedule real reminders (`reminderMinutesOfDay = null`, `isDemo = true`).
 * - History covers the past 30 days through `today` with zero future completion dates.
 * - User backups strictly exclude `is_demo = 1` records.
 */
class DemoDataManager(
    private val database: HabitVaultDatabase,
    private val currentDateProvider: CurrentDateProvider,
    private val onDataChanged: () -> Unit = {},
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val mutex = Mutex()

    suspend fun getStatus(): DemoDataStatus = withContext(Dispatchers.IO) {
        readStatus()
    }

    suspend fun loadDemoData(): DemoOperationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val existingCount = database.habitDao().countDemoHabits()
            if (existingCount > 0) {
                val status = readStatus()
                return@withContext DemoOperationResult(
                    status = status,
                    message = "Demo data is already loaded (${status.demoHabitCount} habits, ${status.demoRoutineCount} routines)."
                )
            }
            val today = currentDateProvider.currentDate.value
            val inserted = insertDeterministicDataset(today)
            onDataChanged()
            DemoOperationResult(
                status = inserted,
                message = "Loaded ${inserted.demoHabitCount} demo habits, ${inserted.demoRoutineCount} routines, and ${inserted.demoCompletionLogCount} history logs."
            )
        }
    }

    suspend fun resetDemoData(): DemoOperationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val today = currentDateProvider.currentDate.value
            removeDemoRecordsInTransaction()
            val inserted = insertDeterministicDataset(today)
            onDataChanged()
            DemoOperationResult(
                status = inserted,
                message = "Demo data reset with fresh 30-day history ending $today."
            )
        }
    }

    suspend fun removeDemoData(): DemoOperationResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val removed = removeDemoRecordsInTransaction()
            onDataChanged()
            val status = readStatus()
            DemoOperationResult(
                status = status,
                message = if (removed > 0) {
                    "Removed all temporary demo data ($removed habit(s)). Your personal records are untouched."
                } else {
                    "No demo data was present."
                }
            )
        }
    }

    private suspend fun readStatus(): DemoDataStatus {
        val habits = database.habitDao().countDemoHabits()
        val routines = database.habitRoutineDao().countDemoRoutines()
        val logs = database.habitCompletionLogDao().countDemoLogs()
        val entries = database.habitProgressEntryDao().countDemoEntries()
        val transactions = database.financeDao().countDemoTransactions()
        val savingsGoals = database.financeDao().countDemoSavingsGoals()
        return DemoDataStatus(
            isLoaded = habits > 0 || routines > 0 || transactions > 0,
            demoHabitCount = habits,
            demoRoutineCount = routines,
            demoCompletionLogCount = logs,
            demoProgressEntryCount = entries,
            demoTransactionCount = transactions,
            demoSavingsGoalCount = savingsGoals
        )
    }

    private suspend fun removeDemoRecordsInTransaction(): Int = database.withTransaction {
        val finDao = database.financeDao()
        finDao.deleteDemoHabitSavingsRules()
        finDao.deleteDemoSavingsContributions()
        finDao.deleteDemoSavingsGoals()
        finDao.deleteDemoBudgets()
        finDao.deleteDemoTransactions()
        finDao.deleteDemoRecurringRules()
        finDao.deleteUnusedDemoCategories()
        database.pendingTransactionDao().deleteDemoPending()
        // FK ON DELETE CASCADE removes all demo completion logs and demo progress entries automatically.
        val deletedHabits = database.habitDao().deleteDemoHabits()
        database.habitRoutineDao().deleteDemoRoutines()
        database.habitCategoryDao().deleteUnusedDemoCategories()
        deletedHabits
    }

    private suspend fun insertDeterministicDataset(today: LocalDate): DemoDataStatus {
        val zoneId = zoneIdProvider()
        val startDay = today.minusDays(HISTORY_DAYS - 1L)
        val createdAtBase = startDay.atStartOfDay(zoneId).toInstant().toEpochMilli()

        database.withTransaction {
            val categoryIds = ensureCategories()
            val routineIds = insertDemoRoutines(createdAtBase)

            val specs = buildDemoHabitSpecs()
            val logsToInsert = mutableListOf<HabitCompletionLogEntity>()
            val entriesToInsert = mutableListOf<HabitProgressEntryEntity>()
            val insertedHabitIds = mutableMapOf<String, Long>()

            specs.forEachIndexed { index, spec ->
                val habitId = database.habitDao().insert(
                    HabitEntity(
                        name = spec.name,
                        description = spec.description,
                        isArchived = false,
                        createdAtEpochMillis = createdAtBase + (index * 1_000L),
                        categoryId = categoryIds.getValue(spec.categoryName),
                        iconKey = spec.iconKey,
                        colorKey = spec.colorKey,
                        frequencyType = spec.frequencyType.key,
                        weekdaysMask = spec.weekdaysMask,
                        weeklyTargetCount = spec.weeklyTargetCount,
                        reminderMinutesOfDay = null, // Demo habits never schedule real reminders.
                        startDateEpochDay = startDay.toEpochDay(),
                        routineId = spec.routineKey?.let { routineIds[it] },
                        routineSortOrder = spec.routineSortOrder,
                        trackingType = spec.trackingType.key,
                        targetValueScaled = spec.targetValueScaled,
                        targetUnit = spec.targetUnit,
                        targetDescription = spec.targetDescription,
                        isDemo = true
                    )
                )
                insertedHabitIds[spec.name] = habitId

                // Generate deterministic 30-day history strictly <= today (zero future dates).
                for (dayOffset in 0 until HISTORY_DAYS) {
                    val date = startDay.plusDays(dayOffset.toLong())
                    if (date.isAfter(today)) continue
                    if (!isScheduledDay(spec, date)) continue

                    val dayBaseMillis = date.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
                    val roll = deterministicRoll(index, dayOffset)

                    when (spec.trackingType) {
                        HabitTrackingType.STANDARD -> {
                            if (roll < spec.completionRatePercent) {
                                logsToInsert.add(
                                    HabitCompletionLogEntity(
                                        habitId = habitId,
                                        dateEpochDay = date.toEpochDay(),
                                        completedAtEpochMillis = dayBaseMillis + (index * 60_000L)
                                    )
                                )
                            }
                        }

                        HabitTrackingType.NUMERIC -> {
                            val target = spec.targetValueScaled ?: continue
                            val achievedRatio = when {
                                roll < spec.completionRatePercent -> {
                                    if (roll % 5 == 0) 1.15 else 1.0
                                }
                                roll < spec.completionRatePercent + 20 -> 0.55 + ((roll % 4) * 0.1)
                                else -> 0.0
                            }
                            if (achievedRatio > 0.0) {
                                val totalScaled = (target * achievedRatio).toLong().coerceAtLeast(1L)
                                // Split into multiple daily entries for realistic demo logs.
                                val firstPart = (totalScaled * 0.45).toLong().coerceAtLeast(1L)
                                val secondPart = (totalScaled - firstPart).coerceAtLeast(0L)
                                entriesToInsert.add(
                                    HabitProgressEntryEntity(
                                        habitId = habitId,
                                        dateEpochDay = date.toEpochDay(),
                                        valueScaled = firstPart,
                                        note = "Morning session",
                                        createdAtEpochMillis = dayBaseMillis
                                    )
                                )
                                if (secondPart > 0L) {
                                    entriesToInsert.add(
                                        HabitProgressEntryEntity(
                                            habitId = habitId,
                                            dateEpochDay = date.toEpochDay(),
                                            valueScaled = secondPart,
                                            note = "Later update",
                                            createdAtEpochMillis = dayBaseMillis + 4 * 3_600_000L
                                        )
                                    )
                                }
                                if (totalScaled >= target) {
                                    logsToInsert.add(
                                        HabitCompletionLogEntity(
                                            habitId = habitId,
                                            dateEpochDay = date.toEpochDay(),
                                            completedAtEpochMillis = dayBaseMillis + 4 * 3_600_000L
                                        )
                                    )
                                }
                            }
                        }

                        HabitTrackingType.DURATION -> {
                            val targetSeconds = spec.targetValueScaled ?: continue
                            val ratio = when {
                                roll < spec.completionRatePercent -> 1.0 + if (roll % 6 == 0) 0.2 else 0.0
                                roll < spec.completionRatePercent + 18 -> 0.5
                                else -> 0.0
                            }
                            if (ratio > 0.0) {
                                val totalSeconds = (targetSeconds * ratio).toLong().coerceAtLeast(60L)
                                entriesToInsert.add(
                                    HabitProgressEntryEntity(
                                        habitId = habitId,
                                        dateEpochDay = date.toEpochDay(),
                                        valueScaled = totalSeconds,
                                        note = "Focused session",
                                        createdAtEpochMillis = dayBaseMillis + 1_800_000L
                                    )
                                )
                                if (totalSeconds >= targetSeconds) {
                                    logsToInsert.add(
                                        HabitCompletionLogEntity(
                                            habitId = habitId,
                                            dateEpochDay = date.toEpochDay(),
                                            completedAtEpochMillis = dayBaseMillis + 1_800_000L + totalSeconds * 1_000L
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (logsToInsert.isNotEmpty()) {
                database.habitCompletionLogDao().insertAll(logsToInsert)
            }
            if (entriesToInsert.isNotEmpty()) {
                database.habitProgressEntryDao().insertAllStrict(entriesToInsert)
            }

            insertDemoFinanceDataset(today, zoneId, insertedHabitIds)
        }

        return readStatus()
    }

    private suspend fun insertDemoFinanceDataset(
        today: LocalDate,
        zoneId: ZoneId,
        insertedHabitIds: Map<String, Long>
    ) {
        val finDao = database.financeDao()
        finDao.insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
        val cats = finDao.getAllCategories().associateBy { "${it.type}:${it.name}" }
        fun catId(type: String, name: String): Long? = cats["$type:$name"]?.id

        val now = today.atTime(10, 0).atZone(zoneId).toInstant().toEpochMilli()
        fun dayMillis(d: LocalDate): Long = d.atTime(12, 30).atZone(zoneId).toInstant().toEpochMilli()

        val tx = mutableListOf<TransactionEntity>()
        val start = today.minusDays(29)
        val salaryCat = catId("INCOME", "Salary")
        val freelanceCat = catId("INCOME", "Freelance")
        val foodCat = catId("EXPENSE", "Food & Dining")
        val grocCat = catId("EXPENSE", "Groceries")
        val transCat = catId("EXPENSE", "Transport")
        val rentCat = catId("EXPENSE", "Bills & Rent")
        val shopCat = catId("EXPENSE", "Shopping")
        val subCat = catId("EXPENSE", "Subscriptions")
        val healthCat = catId("EXPENSE", "Health")

        // Income across the 30-day window (plus 2 prior months for bar-chart richness)
        listOf(0L, 1L, 2L).forEach { monthsAgo ->
            val mDate = today.minusMonths(monthsAgo).withDayOfMonth(1)
            val expMult = when (monthsAgo) {
                0L -> 1.0
                1L -> 0.92
                else -> 1.08
            }
            if (monthsAgo > 0L) {
                tx.add(TransactionEntity(type = "INCOME", amountMinor = 65_00_000L, categoryId = salaryCat, merchant = "Monthly Salary", note = "Demo payroll", paymentMethod = "Bank Transfer", occurredDateEpochDay = mDate.toEpochDay(), occurredAtEpochMillis = dayMillis(mDate), createdAtEpochMillis = now, isDemo = true))
                tx.add(TransactionEntity(type = "EXPENSE", amountMinor = (36_00_000L * expMult).toLong(), categoryId = rentCat, merchant = "Monthly Living", note = "Demo historical summary", paymentMethod = "UPI", occurredDateEpochDay = mDate.plusDays(6).toEpochDay(), occurredAtEpochMillis = dayMillis(mDate.plusDays(6)), createdAtEpochMillis = now, isDemo = true))
            }
        }
        tx.add(TransactionEntity(type = "INCOME", amountMinor = 65_00_000L, categoryId = salaryCat, merchant = "Acme Corp Payroll", note = "Monthly salary", paymentMethod = "Bank Transfer", occurredDateEpochDay = start.plusDays(1).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(1)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "INCOME", amountMinor = 18_50_000L, categoryId = freelanceCat, merchant = "UI Consulting", note = "Design sprint", paymentMethod = "Bank Transfer", occurredDateEpochDay = start.plusDays(14).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(14)), createdAtEpochMillis = now, isDemo = true))

        // Core expenses
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 16_50_000L, categoryId = rentCat, merchant = "Greenview Residency", note = "Apartment rent", paymentMethod = "Bank Transfer", occurredDateEpochDay = start.plusDays(2).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(2)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 1_49_900L, categoryId = subCat, merchant = "Streaming & Cloud", note = "Monthly bundle", paymentMethod = "Card", occurredDateEpochDay = start.plusDays(4).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(4)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 3_20_000L, categoryId = grocCat, merchant = "FreshMart", note = "Weekly groceries", paymentMethod = "UPI", occurredDateEpochDay = start.plusDays(5).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(5)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 98_500L, categoryId = foodCat, merchant = "Filter Coffee Co.", note = "Lunch & coffee", paymentMethod = "UPI", occurredDateEpochDay = start.plusDays(7).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(7)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 1_85_000L, categoryId = transCat, merchant = "Metro & Fuel", note = "Commute pass", paymentMethod = "UPI", occurredDateEpochDay = start.plusDays(9).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(9)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 4_10_000L, categoryId = shopCat, merchant = "Running Shoes", note = "Fitness gear", paymentMethod = "Card", occurredDateEpochDay = start.plusDays(12).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(12)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 2_85_000L, categoryId = grocCat, merchant = "Organic Basket", note = "Produce & dairy", paymentMethod = "UPI", occurredDateEpochDay = start.plusDays(16).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(16)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 1_45_000L, categoryId = foodCat, merchant = "South Spice Kitchen", note = "Weekend dinner", paymentMethod = "UPI", occurredDateEpochDay = start.plusDays(19).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(19)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 1_10_000L, categoryId = healthCat, merchant = "Pharmacy", note = "Vitamins", paymentMethod = "UPI", occurredDateEpochDay = start.plusDays(22).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(22)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 1_90_000L, categoryId = grocCat, merchant = "FreshMart", note = "Midweek restock", paymentMethod = "UPI", occurredDateEpochDay = today.minusDays(2).toEpochDay(), occurredAtEpochMillis = dayMillis(today.minusDays(2)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "EXPENSE", amountMinor = 54_000L, categoryId = foodCat, merchant = "Corner Bakery", note = "Evening snack", paymentMethod = "UPI", occurredDateEpochDay = today.toEpochDay(), occurredAtEpochMillis = dayMillis(today), createdAtEpochMillis = now, isDemo = true))

        // Refund (nets against Shopping) & Transfer (excluded from spend/income)
        tx.add(TransactionEntity(type = "REFUND", amountMinor = 65_000L, categoryId = shopCat, merchant = "Size Exchange Refund", note = "Returned socks", paymentMethod = "Card", occurredDateEpochDay = start.plusDays(15).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(15)), createdAtEpochMillis = now, isDemo = true))
        tx.add(TransactionEntity(type = "TRANSFER", amountMinor = 10_00_000L, categoryId = null, merchant = "Self Transfer to Savings", note = "Excluded from cashflow", paymentMethod = "Bank Transfer", occurredDateEpochDay = start.plusDays(10).toEpochDay(), occurredAtEpochMillis = dayMillis(start.plusDays(10)), createdAtEpochMillis = now, isDemo = true))

        finDao.insertTransactionsStrict(tx)

        // Budgets for current month
        val ym = YearMonth.from(today).toString()
        finDao.insertBudget(BudgetEntity(yearMonth = ym, categoryId = null, limitMinor = 42_00_000L, alertThresholdPercent = 80, isDemo = true))
        foodCat?.let { finDao.insertBudget(BudgetEntity(yearMonth = ym, categoryId = it, limitMinor = 4_50_000L, alertThresholdPercent = 80, isDemo = true)) }
        grocCat?.let { finDao.insertBudget(BudgetEntity(yearMonth = ym, categoryId = it, limitMinor = 9_00_000L, alertThresholdPercent = 80, isDemo = true)) }
        shopCat?.let { finDao.insertBudget(BudgetEntity(yearMonth = ym, categoryId = it, limitMinor = 3_00_000L, alertThresholdPercent = 80, isDemo = true)) }

        // Demo recurring rules
        rentCat?.let {
            finDao.insertRecurringRule(
                RecurringRuleEntity(
                    type = "EXPENSE", title = "House Rent", amountMinor = 16_50_000L,
                    categoryId = it, paymentMethod = "Bank Transfer", frequency = "MONTHLY",
                    startDateEpochDay = today.withDayOfMonth(1).toEpochDay(),
                    nextOccurrenceEpochDay = today.plusMonths(1).withDayOfMonth(1).toEpochDay(),
                    status = "ACTIVE", createdAtEpochMillis = now, isDemo = true
                )
            )
        }
        subCat?.let {
            finDao.insertRecurringRule(
                RecurringRuleEntity(
                    type = "EXPENSE", title = "Streaming & Cloud", amountMinor = 1_49_900L,
                    categoryId = it, paymentMethod = "Card", frequency = "MONTHLY",
                    startDateEpochDay = today.withDayOfMonth(5).toEpochDay(),
                    nextOccurrenceEpochDay = today.plusMonths(1).withDayOfMonth(5).toEpochDay(),
                    status = "ACTIVE", createdAtEpochMillis = now, isDemo = true
                )
            )
        }

        // Demo Savings Goals & Contributions
        val emergencyId = finDao.insertSavingsGoal(
            SavingsGoalEntity(name = "Emergency Fund", targetMinor = 1_50_00_000L, targetDateEpochDay = today.plusMonths(8).toEpochDay(), iconKey = "heart", colorKey = "emerald", createdAtEpochMillis = now, isDemo = true)
        )
        val techId = finDao.insertSavingsGoal(
            SavingsGoalEntity(name = "Tech Upgrade", targetMinor = 60_00_000L, targetDateEpochDay = today.plusMonths(5).toEpochDay(), iconKey = "bolt", colorKey = "indigo", createdAtEpochMillis = now, isDemo = true)
        )
        finDao.insertSavingsContribution(SavingsContributionEntity(goalId = emergencyId, type = "CONTRIBUTION", amountMinor = 55_00_000L, dateEpochDay = start.plusDays(2).toEpochDay(), note = "Initial balance", status = "CONFIRMED", createdAtEpochMillis = now, isDemo = true))
        finDao.insertSavingsContribution(SavingsContributionEntity(goalId = techId, type = "CONTRIBUTION", amountMinor = 18_00_000L, dateEpochDay = start.plusDays(6).toEpochDay(), note = "Monthly transfer", status = "CONFIRMED", createdAtEpochMillis = now, isDemo = true))

        // Demo Habit-Linked Savings Rules + sample confirmed & pending rewards
        val walkHabitId = insertedHabitIds["Morning Walk"]
        val readHabitId = insertedHabitIds["Reading"]
        if (walkHabitId != null) {
            val r1 = finDao.insertHabitSavingsRule(HabitSavingsRuleEntity(habitId = walkHabitId, goalId = emergencyId, triggerType = "DAILY_COMPLETION", amountMinor = 5_000L, requiresConfirmation = true, isEnabled = true, isDemo = true))
            finDao.insertSavingsContribution(SavingsContributionEntity(goalId = emergencyId, type = "HABIT_REWARD", amountMinor = 5_000L, dateEpochDay = today.minusDays(1).toEpochDay(), note = "Reward: Morning Walk", sourceHabitId = walkHabitId, sourceRuleId = r1, status = "CONFIRMED", createdAtEpochMillis = now, isDemo = true))
            finDao.insertSavingsContribution(SavingsContributionEntity(goalId = emergencyId, type = "HABIT_REWARD", amountMinor = 5_000L, dateEpochDay = today.toEpochDay(), note = "Reward: Morning Walk", sourceHabitId = walkHabitId, sourceRuleId = r1, status = "PENDING", createdAtEpochMillis = now, isDemo = true))
        }
        if (readHabitId != null) {
            finDao.insertHabitSavingsRule(HabitSavingsRuleEntity(habitId = readHabitId, goalId = techId, triggerType = "DAILY_COMPLETION", amountMinor = 10_000L, requiresConfirmation = false, isEnabled = true, isDemo = true))
        }

        // Demo Pending Transaction candidates (strictly isolated with is_demo = 1, zero raw SMS text stored).
        database.pendingTransactionDao().insertIgnoreDuplicate(
            PendingTransactionEntity(
                dedupKey = "demo_pending_phonepe_abc_450",
                type = "EXPENSE",
                amountMinor = 45_000L,
                currencyCode = "INR",
                merchant = "ABC Store",
                suggestedCategoryId = shopCat,
                paymentMethod = "UPI",
                accountLast4 = "4821",
                referenceId = "DEMO450REF1",
                detectionSource = "NOTIFICATION",
                sourceApp = "PhonePe",
                sourcePackage = "com.phonepe.app",
                confidence = "HIGH",
                duplicateHint = null,
                occurredDateEpochDay = today.toEpochDay(),
                occurredAtEpochMillis = now,
                status = "PENDING",
                createdAtEpochMillis = now,
                isDemo = true
            )
        )
        database.pendingTransactionDao().insertIgnoreDuplicate(
            PendingTransactionEntity(
                dedupKey = "demo_pending_sms_bakery_540",
                type = "EXPENSE",
                amountMinor = 54_000L,
                currencyCode = "INR",
                merchant = "Corner Bakery",
                suggestedCategoryId = foodCat,
                paymentMethod = "UPI",
                accountLast4 = "4821",
                referenceId = "DEMO540REF2",
                detectionSource = "SMS",
                sourceApp = "SMS (HDFCBK)",
                sourcePackage = "VM-HDFCBK",
                confidence = "MEDIUM",
                duplicateHint = "Possible duplicate of Corner Bakery on $today.",
                occurredDateEpochDay = today.toEpochDay(),
                occurredAtEpochMillis = now - 3_600_000L,
                status = "PENDING",
                createdAtEpochMillis = now - 3_600_000L,
                isDemo = true
            )
        )
    }

    private suspend fun ensureCategories(): Map<String, Long> {
        val needed = listOf(
            Triple("Health", "heart", "emerald"),
            Triple("Fitness", "flame", "coral"),
            Triple("Focus", "bolt", "indigo"),
            Triple("Learning", "book", "blue"),
            Triple("Mindfulness", "moon", "teal"),
            Triple("Personal", "star", "amber")
        )
        val result = mutableMapOf<String, Long>()
        for ((name, icon, color) in needed) {
            val existing = database.habitCategoryDao().getByNameIgnoringCase(name)
            val id = if (existing != null) {
                existing.id
            } else {
                val nextOrder = database.habitCategoryDao().getNextSortOrder()
                database.habitCategoryDao().insert(
                    HabitCategoryEntity(
                        name = name,
                        iconKey = icon,
                        colorKey = color,
                        sortOrder = nextOrder,
                        isDemo = true
                    )
                )
            }
            result[name] = id
        }
        return result
    }

    private suspend fun insertDemoRoutines(createdAtBase: Long): Map<String, Long> {
        val specs = listOf(
            DemoRoutineSpec("morning", "Morning Productivity", "Energizing start to the day.", "flame", "amber", 6 * 60, 9 * 60),
            DemoRoutineSpec("study", "Study Routine", "Focused deep-learning block.", "book", "blue", 9 * 60 + 30, 12 * 60),
            DemoRoutineSpec("fitness", "Fitness Routine", "Strength, movement, and hydration.", "bolt", "coral", 17 * 60, 18 * 60 + 30),
            DemoRoutineSpec("evening", "Evening Wind-down", "Reflect, read, and sleep well.", "moon", "indigo", 21 * 60, 22 * 60 + 30),
            // Intentionally left empty for UI testing of collapsed empty routine cards.
            DemoRoutineSpec("weekend", "Weekend Routine", "Reset and prepare for the upcoming week.", "star", "teal", 9 * 60, 12 * 60)
        )
        val baseOrder = database.habitRoutineDao().getNextSortOrder()
        val ids = mutableMapOf<String, Long>()
        specs.forEachIndexed { idx, spec ->
            val uniqueName = if (database.habitRoutineDao().getByNameIgnoringCase(spec.name) == null) {
                spec.name
            } else {
                "${spec.name} (Demo)"
            }
            val id = database.habitRoutineDao().insert(
                HabitRoutineEntity(
                    name = uniqueName,
                    description = spec.description,
                    iconKey = spec.iconKey,
                    colorKey = spec.colorKey,
                    sortOrder = baseOrder + idx,
                    startTimeMinutes = spec.startMinutes,
                    endTimeMinutes = spec.endMinutes,
                    createdAtEpochMillis = createdAtBase + (idx * 500L),
                    isDemo = true
                )
            )
            ids[spec.key] = id
        }
        return ids
    }

    private fun isScheduledDay(spec: DemoHabitSpec, date: LocalDate): Boolean {
        if (spec.frequencyType == HabitFrequencyType.DAILY) return true
        if (spec.frequencyType == HabitFrequencyType.CUSTOM_WEEKLY) return true
        val bit = 1 shl (date.dayOfWeek.value - 1)
        return (spec.weekdaysMask and bit) != 0
    }

    /**
     * Deterministic pseudo-random roll in `0..99` so demo datasets are repeatable.
     */
    private fun deterministicRoll(habitIndex: Int, dayOffset: Int): Int {
        val raw = (habitIndex * 37 + dayOffset * 17 + (habitIndex * dayOffset * 3) + 13) % 100
        return if (raw < 0) raw + 100 else raw
    }

    private data class DemoRoutineSpec(
        val key: String,
        val name: String,
        val description: String,
        val iconKey: String,
        val colorKey: String,
        val startMinutes: Int,
        val endMinutes: Int
    )

    private data class DemoHabitSpec(
        val name: String,
        val description: String,
        val categoryName: String,
        val iconKey: String,
        val colorKey: String,
        val frequencyType: HabitFrequencyType = HabitFrequencyType.DAILY,
        val weekdaysMask: Int = ALL_DAYS_MASK,
        val weeklyTargetCount: Int = 7,
        val routineKey: String? = null,
        val routineSortOrder: Int = 0,
        val trackingType: HabitTrackingType = HabitTrackingType.STANDARD,
        val targetValueScaled: Long? = null,
        val targetUnit: String = "",
        val targetDescription: String = "",
        val completionRatePercent: Int = 75
    )

    private fun buildDemoHabitSpecs(): List<DemoHabitSpec> {
        val monToFri = (1 shl (DayOfWeek.MONDAY.value - 1)) or
            (1 shl (DayOfWeek.TUESDAY.value - 1)) or
            (1 shl (DayOfWeek.WEDNESDAY.value - 1)) or
            (1 shl (DayOfWeek.THURSDAY.value - 1)) or
            (1 shl (DayOfWeek.FRIDAY.value - 1))

        return listOf(
            // 7 Standard habits
            DemoHabitSpec("Morning Walk", "Brisk 20-minute outdoor walk", "Fitness", "flame", "emerald", routineKey = "morning", routineSortOrder = 0, completionRatePercent = 82),
            DemoHabitSpec("Meditation", "Mindful breathing practice", "Mindfulness", "moon", "teal", routineKey = "morning", routineSortOrder = 1, completionRatePercent = 76),
            DemoHabitSpec("Daily Planning", "Review top 3 priorities", "Focus", "bolt", "amber", frequencyType = HabitFrequencyType.SELECTED_WEEKDAYS, weekdaysMask = monToFri, routineKey = "morning", routineSortOrder = 2, completionRatePercent = 85),
            DemoHabitSpec("Reading", "Evening book reading", "Learning", "book", "blue", routineKey = "evening", routineSortOrder = 0, completionRatePercent = 72),
            DemoHabitSpec("Exercise", "Full-body workout session", "Fitness", "flame", "coral", frequencyType = HabitFrequencyType.CUSTOM_WEEKLY, weeklyTargetCount = 4, routineKey = "fitness", routineSortOrder = 0, completionRatePercent = 65),
            DemoHabitSpec("Journaling", "Write 3 highlights and reflections", "Mindfulness", "star", "indigo", routineKey = "evening", routineSortOrder = 1, completionRatePercent = 68),
            DemoHabitSpec("Sleep Before 11 PM", "Lights out for restful sleep", "Health", "moon", "indigo", routineKey = "evening", routineSortOrder = 2, completionRatePercent = 60),

            // 5 Numeric habits
            DemoHabitSpec("Drink Water", "Stay hydrated throughout the day", "Health", "drop", "teal", routineKey = "morning", routineSortOrder = 3, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 2_000_000L, targetUnit = "ml", targetDescription = "2,000 ml daily", completionRatePercent = 78),
            DemoHabitSpec("Read 30 pages", "Track pages completed", "Learning", "book", "blue", routineKey = "study", routineSortOrder = 0, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 30_000L, targetUnit = "pages", targetDescription = "30 pages per day", completionRatePercent = 64),
            DemoHabitSpec("Walk 10,000 steps", "Daily step target", "Fitness", "flame", "emerald", routineKey = "fitness", routineSortOrder = 1, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 10_000_000L, targetUnit = "steps", targetDescription = "10,000 steps daily", completionRatePercent = 70),
            DemoHabitSpec("Study 120 minutes", "Accumulated study minutes", "Learning", "bolt", "indigo", frequencyType = HabitFrequencyType.SELECTED_WEEKDAYS, weekdaysMask = monToFri, routineKey = "study", routineSortOrder = 1, trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 120_000L, targetUnit = "min", targetDescription = "120 min on weekdays", completionRatePercent = 58),
            DemoHabitSpec("Save ₹500", "Daily savings goal", "Personal", "star", "amber", trackingType = HabitTrackingType.NUMERIC, targetValueScaled = 500_000L, targetUnit = "₹", targetDescription = "Emergency fund", completionRatePercent = 74),

            // 3 Duration habits (seconds stored)
            DemoHabitSpec("Exercise for 30 minutes", "Timed cardio or strength", "Fitness", "bolt", "coral", routineKey = "fitness", routineSortOrder = 2, trackingType = HabitTrackingType.DURATION, targetValueScaled = 30L * 60L, targetUnit = "min", targetDescription = "30 min timed workout", completionRatePercent = 67),
            DemoHabitSpec("Study for 60 minutes", "Deep-work timer session", "Focus", "book", "blue", routineKey = "study", routineSortOrder = 2, trackingType = HabitTrackingType.DURATION, targetValueScaled = 60L * 60L, targetUnit = "min", targetDescription = "60 min focus block", completionRatePercent = 56),
            DemoHabitSpec("Meditation for 15 minutes", "Quiet timed mindfulness", "Mindfulness", "moon", "teal", routineKey = "evening", routineSortOrder = 3, trackingType = HabitTrackingType.DURATION, targetValueScaled = 15L * 60L, targetUnit = "min", targetDescription = "15 min calm session", completionRatePercent = 75)
        )
    }

    companion object {
        const val HISTORY_DAYS: Int = 30
        private const val ALL_DAYS_MASK: Int = 127
    }
}
