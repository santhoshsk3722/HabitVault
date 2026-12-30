package com.habitvault.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.BudgetEntity
import com.habitvault.app.data.local.entity.FinanceCategoryEntity
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import com.habitvault.app.data.local.entity.HabitRoutineEntity
import com.habitvault.app.data.local.entity.HabitSavingsRuleEntity
import com.habitvault.app.data.local.entity.RecurringRuleEntity
import com.habitvault.app.data.local.entity.SavingsContributionEntity
import com.habitvault.app.data.local.entity.SavingsGoalEntity
import com.habitvault.app.data.local.entity.TransactionEntity
import com.habitvault.app.data.reminder.ExactAlarmPromptStore
import com.habitvault.app.data.reminder.ReminderDeduplicationStore
import com.habitvault.app.domain.backup.BackupBudget
import com.habitvault.app.domain.backup.BackupCategory
import com.habitvault.app.domain.backup.BackupCompletionLog
import com.habitvault.app.domain.backup.BackupFinanceBundle
import com.habitvault.app.domain.backup.BackupFinanceCategory
import com.habitvault.app.domain.backup.BackupHabit
import com.habitvault.app.domain.backup.BackupHabitSavingsRule
import com.habitvault.app.domain.backup.BackupParseResult
import com.habitvault.app.domain.backup.BackupPayload
import com.habitvault.app.domain.backup.BackupPreferences
import com.habitvault.app.domain.backup.BackupProgressEntry
import com.habitvault.app.domain.backup.BackupRecurringRule
import com.habitvault.app.domain.backup.BackupRoutine
import com.habitvault.app.domain.backup.BackupSavingsContribution
import com.habitvault.app.domain.backup.BackupSavingsGoal
import com.habitvault.app.domain.backup.BackupSummary
import com.habitvault.app.domain.backup.BackupTransaction
import com.habitvault.app.domain.reminder.HabitReminderScheduler
import com.habitvault.app.domain.repository.HabitRepository
import com.habitvault.app.domain.time.CurrentDateProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

class LocalBackupManager(
    private val context: Context,
    private val database: HabitVaultDatabase,
    private val habitRepository: HabitRepository,
    private val reminderScheduler: HabitReminderScheduler,
    private val currentDateProvider: CurrentDateProvider,
    private val exactAlarmPromptStore: ExactAlarmPromptStore = ExactAlarmPromptStore(context),
    private val dedupStore: ReminderDeduplicationStore = ReminderDeduplicationStore(context),
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
    private val onDataRestored: () -> Unit = {}
) {

    suspend fun buildBackupPayload(): BackupPayload = withContext(Dispatchers.IO) {
        val today = currentDateProvider.currentDate.value
        val appVersionName = resolveAppVersionName()

        val snapshot = database.withTransaction {
            val finDao = database.financeDao()
            // Strictly exclude temporary demo data (is_demo = 1) and staging `pending_transactions`
            // (so unconfirmed SMS/notification detections never enter user backups).
            val cats = database.habitCategoryDao().getGenuineCategories()
            val rots = database.habitRoutineDao().getGenuineRoutines()
            val habs = database.habitDao().getGenuineHabits()
            val completionLogs = database.habitCompletionLogDao().getGenuineLogs()
            val entries = database.habitProgressEntryDao().getGenuineEntries()
            val finCats = finDao.getGenuineCategories()
            val finRules = finDao.getGenuineRecurringRules()
            val finTx = finDao.getGenuineTransactions()
            val finBudgets = finDao.getGenuineBudgets()
            val finGoals = finDao.getGenuineSavingsGoals()
            val finContribs = finDao.getGenuineSavingsContributions()
            val finHabitRules = finDao.getGenuineHabitSavingsRules()
            listOf(cats, rots, habs, completionLogs, entries, finCats, finRules, finTx, finBudgets, finGoals, finContribs, finHabitRules)
        }
        @Suppress("UNCHECKED_CAST")
        val categoryEntities = snapshot[0] as List<HabitCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val routineEntities = snapshot[1] as List<HabitRoutineEntity>
        @Suppress("UNCHECKED_CAST")
        val habitEntities = snapshot[2] as List<HabitEntity>
        @Suppress("UNCHECKED_CAST")
        val logEntities = snapshot[3] as List<HabitCompletionLogEntity>
        @Suppress("UNCHECKED_CAST")
        val entryEntities = snapshot[4] as List<HabitProgressEntryEntity>
        @Suppress("UNCHECKED_CAST")
        val finCatEntities = snapshot[5] as List<FinanceCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val finRuleEntities = snapshot[6] as List<RecurringRuleEntity>
        @Suppress("UNCHECKED_CAST")
        val finTxEntities = snapshot[7] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val finBudgetEntities = snapshot[8] as List<BudgetEntity>
        @Suppress("UNCHECKED_CAST")
        val finGoalEntities = snapshot[9] as List<SavingsGoalEntity>
        @Suppress("UNCHECKED_CAST")
        val finContribEntities = snapshot[10] as List<SavingsContributionEntity>
        @Suppress("UNCHECKED_CAST")
        val finHabitRuleEntities = snapshot[11] as List<HabitSavingsRuleEntity>

        val sentTodayIds = dedupStore.getHabitIdsSentForDate(today)

        val financeBundle = BackupFinanceBundle(
            categories = finCatEntities.map {
                BackupFinanceCategory(it.id, it.name, it.type, it.iconKey, it.colorKey, it.sortOrder)
            },
            recurringRules = finRuleEntities.map {
                BackupRecurringRule(
                    id = it.id,
                    type = it.type,
                    title = it.title,
                    amountMinor = it.amountMinor,
                    currencyCode = it.currencyCode,
                    categoryId = it.categoryId,
                    paymentMethod = it.paymentMethod,
                    frequency = it.frequency,
                    intervalCount = it.intervalCount,
                    startDateEpochDay = it.startDateEpochDay,
                    nextOccurrenceEpochDay = it.nextOccurrenceEpochDay,
                    endDateEpochDay = it.endDateEpochDay,
                    status = it.status,
                    createdAtEpochMillis = it.createdAtEpochMillis
                )
            },
            transactions = finTxEntities.map {
                BackupTransaction(
                    id = it.id,
                    type = it.type,
                    amountMinor = it.amountMinor,
                    currencyCode = it.currencyCode,
                    categoryId = it.categoryId,
                    merchant = it.merchant,
                    note = it.note,
                    paymentMethod = it.paymentMethod,
                    accountLast4 = it.accountLast4,
                    occurredDateEpochDay = it.occurredDateEpochDay,
                    occurredAtEpochMillis = it.occurredAtEpochMillis,
                    recurringRuleId = it.recurringRuleId,
                    recurringOccurrenceDay = it.recurringOccurrenceDay,
                    createdAtEpochMillis = it.createdAtEpochMillis
                )
            },
            budgets = finBudgetEntities.map {
                BackupBudget(it.id, it.yearMonth, it.categoryId, it.limitMinor, it.currencyCode, it.alertThresholdPercent, it.rolloverEnabled)
            },
            savingsGoals = finGoalEntities.map {
                BackupSavingsGoal(it.id, it.name, it.description, it.targetMinor, it.currencyCode, it.targetDateEpochDay, it.iconKey, it.colorKey, it.status, it.isArchived, it.createdAtEpochMillis)
            },
            savingsContributions = finContribEntities.map {
                BackupSavingsContribution(it.id, it.goalId, it.type, it.amountMinor, it.currencyCode, it.dateEpochDay, it.note, it.sourceHabitId, it.sourceRuleId, it.status, it.createdAtEpochMillis)
            },
            habitSavingsRules = finHabitRuleEntities.map {
                BackupHabitSavingsRule(it.id, it.habitId, it.goalId, it.triggerType, it.amountMinor, it.currencyCode, it.requiresConfirmation, it.isEnabled)
            }
        )

        BackupPayload(
            format = BackupPayload.FORMAT_ID,
            backupVersion = BackupPayload.CURRENT_BACKUP_VERSION,
            dbSchemaVersion = BackupPayload.CURRENT_DB_SCHEMA_VERSION,
            exportedAtEpochMillis = nowEpochMillis(),
            appVersionName = appVersionName,
            categories = categoryEntities.map {
                BackupCategory(
                    id = it.id,
                    name = it.name,
                    iconKey = it.iconKey,
                    colorKey = it.colorKey,
                    sortOrder = it.sortOrder
                )
            },
            routines = routineEntities.map {
                BackupRoutine(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    iconKey = it.iconKey,
                    colorKey = it.colorKey,
                    sortOrder = it.sortOrder,
                    startTimeMinutes = it.startTimeMinutes,
                    endTimeMinutes = it.endTimeMinutes,
                    createdAtEpochMillis = it.createdAtEpochMillis
                )
            },
            habits = habitEntities.map {
                BackupHabit(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    isArchived = it.isArchived,
                    createdAtEpochMillis = it.createdAtEpochMillis,
                    categoryId = it.categoryId,
                    iconKey = it.iconKey,
                    colorKey = it.colorKey,
                    frequencyType = it.frequencyType,
                    weekdaysMask = it.weekdaysMask,
                    weeklyTargetCount = it.weeklyTargetCount,
                    reminderMinutesOfDay = it.reminderMinutesOfDay,
                    startDateEpochDay = it.startDateEpochDay,
                    routineId = it.routineId,
                    routineSortOrder = it.routineSortOrder,
                    trackingType = it.trackingType,
                    targetValueScaled = it.targetValueScaled,
                    targetUnit = it.targetUnit,
                    targetDescription = it.targetDescription
                )
            },
            completionLogs = logEntities.map {
                BackupCompletionLog(
                    id = it.id,
                    habitId = it.habitId,
                    dateEpochDay = it.dateEpochDay,
                    completedAtEpochMillis = it.completedAtEpochMillis
                )
            },
            progressEntries = entryEntities.map {
                BackupProgressEntry(
                    id = it.id,
                    habitId = it.habitId,
                    dateEpochDay = it.dateEpochDay,
                    valueScaled = it.valueScaled,
                    note = it.note,
                    createdAtEpochMillis = it.createdAtEpochMillis
                )
            },
            finance = financeBundle,
            preferences = BackupPreferences(
                hasPromptedExactAlarm = exactAlarmPromptStore.hasPrompted(),
                reminderDedupEpochDay = today.toEpochDay(),
                reminderDedupHabitIds = sentTodayIds
            )
        )
    }

    suspend fun exportToUri(uri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val payload = buildBackupPayload()
        val json = BackupJsonCodec.encode(payload)
        val outputStream = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Unable to open destination file for writing.")
        outputStream.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
            stream.flush()
        }
        payload.toSummary()
    }

    suspend fun readAndValidateFromUri(uri: Uri): BackupParseResult = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext BackupParseResult.Failure("Unable to open selected backup file.")
            val bytes = inputStream.use { stream ->
                stream.readBytes()
            }
            if (bytes.size > MAX_BACKUP_BYTES) {
                return@withContext BackupParseResult.Failure("Backup file is too large to restore.")
            }
            BackupJsonCodec.decodeAndValidate(bytes.toString(Charsets.UTF_8))
        } catch (e: IOException) {
            BackupParseResult.Failure("Failed to read backup file: ${e.message}")
        } catch (e: SecurityException) {
            BackupParseResult.Failure("Permission denied while reading backup file.")
        }
    }

    suspend fun restoreBackup(payload: BackupPayload): BackupSummary = withContext(Dispatchers.IO) {
        // Re-validate in memory before altering live database state.
        val validated = BackupJsonCodec.decodeAndValidate(BackupJsonCodec.encode(payload))
        if (validated is BackupParseResult.Failure) {
            throw IllegalArgumentException(validated.errorMessage)
        }

        val previousHabitIds = database.habitDao().getAllHabits().map { it.id }

        database.withTransaction {
            val finDao = database.financeDao()
            // Delete child tables before parent tables to satisfy foreign keys.
            finDao.deleteAllHabitSavingsRules()
            finDao.deleteAllSavingsContributions()
            finDao.deleteAllSavingsGoals()
            finDao.deleteAllBudgets()
            finDao.deleteAllTransactions()
            finDao.deleteAllRecurringRules()
            finDao.deleteAllCategories()

            database.habitProgressEntryDao().deleteAll()
            database.habitCompletionLogDao().deleteAll()
            database.habitDao().deleteAll()
            database.habitRoutineDao().deleteAll()
            database.habitCategoryDao().deleteAll()

            database.habitCategoryDao().insertAllStrict(
                payload.categories.map {
                    HabitCategoryEntity(
                        id = it.id,
                        name = it.name,
                        iconKey = it.iconKey,
                        colorKey = it.colorKey,
                        sortOrder = it.sortOrder
                    )
                }
            )
            if (payload.routines.isNotEmpty()) {
                database.habitRoutineDao().insertAllStrict(
                    payload.routines.map {
                        HabitRoutineEntity(
                            id = it.id,
                            name = it.name,
                            description = it.description,
                            iconKey = it.iconKey,
                            colorKey = it.colorKey,
                            sortOrder = it.sortOrder,
                            startTimeMinutes = it.startTimeMinutes,
                            endTimeMinutes = it.endTimeMinutes,
                            createdAtEpochMillis = it.createdAtEpochMillis
                        )
                    }
                )
            }
            database.habitDao().insertAll(
                payload.habits.map {
                    HabitEntity(
                        id = it.id,
                        name = it.name,
                        description = it.description,
                        isArchived = it.isArchived,
                        createdAtEpochMillis = it.createdAtEpochMillis,
                        categoryId = it.categoryId,
                        iconKey = it.iconKey,
                        colorKey = it.colorKey,
                        frequencyType = it.frequencyType,
                        weekdaysMask = it.weekdaysMask,
                        weeklyTargetCount = it.weeklyTargetCount,
                        reminderMinutesOfDay = it.reminderMinutesOfDay,
                        startDateEpochDay = it.startDateEpochDay,
                        routineId = it.routineId,
                        routineSortOrder = it.routineSortOrder,
                        trackingType = it.trackingType,
                        targetValueScaled = it.targetValueScaled,
                        targetUnit = it.targetUnit,
                        targetDescription = it.targetDescription
                    )
                }
            )
            database.habitCompletionLogDao().insertAll(
                payload.completionLogs.map {
                    HabitCompletionLogEntity(
                        id = it.id,
                        habitId = it.habitId,
                        dateEpochDay = it.dateEpochDay,
                        completedAtEpochMillis = it.completedAtEpochMillis
                    )
                }
            )
            if (payload.progressEntries.isNotEmpty()) {
                database.habitProgressEntryDao().insertAllStrict(
                    payload.progressEntries.map {
                        HabitProgressEntryEntity(
                            id = it.id,
                            habitId = it.habitId,
                            dateEpochDay = it.dateEpochDay,
                            valueScaled = it.valueScaled,
                            note = it.note,
                            createdAtEpochMillis = it.createdAtEpochMillis
                        )
                    }
                )
            }

            val fin = payload.finance
            if (fin != null && fin.categories.isNotEmpty()) {
                finDao.insertCategoriesStrict(
                    fin.categories.map {
                        FinanceCategoryEntity(it.id, it.name, it.type, it.iconKey, it.colorKey, it.sortOrder)
                    }
                )
                if (fin.recurringRules.isNotEmpty()) {
                    finDao.insertRecurringRulesStrict(
                        fin.recurringRules.map {
                            RecurringRuleEntity(
                                id = it.id,
                                type = it.type,
                                title = it.title,
                                amountMinor = it.amountMinor,
                                currencyCode = it.currencyCode,
                                categoryId = it.categoryId,
                                paymentMethod = it.paymentMethod,
                                frequency = it.frequency,
                                intervalCount = it.intervalCount,
                                startDateEpochDay = it.startDateEpochDay,
                                nextOccurrenceEpochDay = it.nextOccurrenceEpochDay,
                                endDateEpochDay = it.endDateEpochDay,
                                status = it.status,
                                createdAtEpochMillis = it.createdAtEpochMillis
                            )
                        }
                    )
                }
                if (fin.transactions.isNotEmpty()) {
                    finDao.insertTransactionsStrict(
                        fin.transactions.map {
                            TransactionEntity(
                                id = it.id,
                                type = it.type,
                                amountMinor = it.amountMinor,
                                currencyCode = it.currencyCode,
                                categoryId = it.categoryId,
                                merchant = it.merchant,
                                note = it.note,
                                paymentMethod = it.paymentMethod,
                                accountLast4 = it.accountLast4,
                                occurredDateEpochDay = it.occurredDateEpochDay,
                                occurredAtEpochMillis = it.occurredAtEpochMillis,
                                recurringRuleId = it.recurringRuleId,
                                recurringOccurrenceDay = it.recurringOccurrenceDay,
                                createdAtEpochMillis = it.createdAtEpochMillis
                            )
                        }
                    )
                }
                if (fin.budgets.isNotEmpty()) {
                    finDao.insertBudgetsStrict(
                        fin.budgets.map {
                            BudgetEntity(it.id, it.yearMonth, it.categoryId, it.limitMinor, it.currencyCode, it.alertThresholdPercent, it.rolloverEnabled)
                        }
                    )
                }
                if (fin.savingsGoals.isNotEmpty()) {
                    finDao.insertSavingsGoalsStrict(
                        fin.savingsGoals.map {
                            SavingsGoalEntity(it.id, it.name, it.description, it.targetMinor, it.currencyCode, it.targetDateEpochDay, it.iconKey, it.colorKey, it.status, it.isArchived, it.createdAtEpochMillis)
                        }
                    )
                }
                if (fin.savingsContributions.isNotEmpty()) {
                    finDao.insertSavingsContributionsStrict(
                        fin.savingsContributions.map {
                            SavingsContributionEntity(it.id, it.goalId, it.type, it.amountMinor, it.currencyCode, it.dateEpochDay, it.note, it.sourceHabitId, it.sourceRuleId, it.status, it.createdAtEpochMillis)
                        }
                    )
                }
                if (fin.habitSavingsRules.isNotEmpty()) {
                    finDao.insertHabitSavingsRulesStrict(
                        fin.habitSavingsRules.map {
                            HabitSavingsRuleEntity(it.id, it.habitId, it.goalId, it.triggerType, it.amountMinor, it.currencyCode, it.requiresConfirmation, it.isEnabled)
                        }
                    )
                }
            } else {
                // Legacy v3–v6 backup without finance data: re-seed default categories so Money Vault works immediately.
                finDao.insertCategoriesIgnore(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES)
            }
        }

        // Cancel all alarms from pre-restore habits before scheduling restored reminders.
        for (oldId in previousHabitIds) {
            reminderScheduler.cancelReminder(oldId)
        }

        exactAlarmPromptStore.setPrompted(payload.preferences.hasPromptedExactAlarm)
        val today = currentDateProvider.currentDate.value
        if (payload.preferences.reminderDedupEpochDay == today.toEpochDay()) {
            dedupStore.replaceAllForDate(today, payload.preferences.reminderDedupHabitIds)
        } else {
            dedupStore.clearAll()
        }

        val restoredActiveHabits = habitRepository.getActiveHabitsSnapshot()
        reminderScheduler.rescheduleAll(restoredActiveHabits)
        currentDateProvider.refreshNow()
        onDataRestored()

        payload.toSummary()
    }

    fun suggestedBackupFileName(date: LocalDate = currentDateProvider.currentDate.value): String =
        "HabitVault-backup-${date}.json"

    private fun resolveAppVersionName(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (_: Exception) {
        "unknown"
    }

    companion object {
        private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024 // 20 MB safety guard
    }
}
