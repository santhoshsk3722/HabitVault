package com.habitvault.app.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.habitvault.app.data.local.HabitVaultDatabase
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitVaultMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbFile: File = context.getDatabasePath("migration_test_${System.nanoTime()}.db")

    @After
    fun tearDown() {
        dbFile.delete()
    }

    @Test
    fun migrate1To3PreservesExistingHabitsSeedsCategoriesAndValidatesRoomSchema() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        createDatabaseFromExportedSchema(
            version = 1,
            schemaFileName = "1.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `habits` (`id`, `name`, `description`, `is_archived`, `created_at_epoch_millis`)
                    VALUES (42, 'Evening journal', 'Write 3 highlights', 0, $createdAtMillis)
                    """.trimIndent()
                )
            }
        )

        val migratedRoomDb = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_1_2,
                HabitVaultDatabase.MIGRATION_2_3,
                HabitVaultDatabase.MIGRATION_3_4,
                HabitVaultDatabase.MIGRATION_4_5,
                HabitVaultDatabase.MIGRATION_5_6,
                HabitVaultDatabase.MIGRATION_6_7,
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val categories = migratedRoomDb.habitCategoryDao().observeAllCategories().first()
            assertEquals(HabitVaultDatabase.DEFAULT_CATEGORIES.size, categories.size)
            assertEquals("check", categories.first { it.id == 1L }.iconKey)
            assertEquals("heart", categories.first { it.id == 2L }.iconKey)

            val habits = migratedRoomDb.habitDao().observeActiveHabitsWithCategory().first()
            assertEquals(1, habits.size)
            val migrated = habits.first()
            assertEquals(42L, migrated.habit.id)
            assertEquals("Evening journal", migrated.habit.name)
            assertEquals("Write 3 highlights", migrated.habit.description)
            assertEquals(false, migrated.habit.isArchived)
            assertEquals(createdAtMillis, migrated.habit.createdAtEpochMillis)
            assertEquals(HabitVaultDatabase.DEFAULT_CATEGORY_ID, migrated.habit.categoryId)
            assertEquals("General", migrated.categoryName)
            assertEquals("DAILY", migrated.habit.frequencyType)
            assertEquals(127, migrated.habit.weekdaysMask)
            assertEquals(createdAtMillis / 86_400_000L, migrated.habit.startDateEpochDay)

            val day = LocalDate.of(2026, 12, 29).toEpochDay()
            val inserted = migratedRoomDb.habitCompletionLogDao().insertIgnoreDuplicate(
                HabitCompletionLogEntity(
                    habitId = 42L,
                    dateEpochDay = day,
                    completedAtEpochMillis = createdAtMillis
                )
            )
            val duplicate = migratedRoomDb.habitCompletionLogDao().insertIgnoreDuplicate(
                HabitCompletionLogEntity(
                    habitId = 42L,
                    dateEpochDay = day,
                    completedAtEpochMillis = createdAtMillis + 1_000L
                )
            )
            assertNotNull(inserted)
            assertEquals(-1L, duplicate)
            assertEquals(1, migratedRoomDb.habitCompletionLogDao().observeLogsForHabit(42L).first().size)
        } finally {
            migratedRoomDb.close()
        }
    }

    @Test
    fun migrate2To3PreservesUserCategoriesHabitsAndCompletionLogs() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        val epochDay = LocalDate.of(2026, 12, 28).toEpochDay()
        createDatabaseFromExportedSchema(
            version = 2,
            schemaFileName = "2.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `habit_categories` (`id`, `name`, `color_key`, `sort_order`)
                    VALUES (1, 'General', 'slate', 0),
                           (10, 'Custom Art', 'rose', 1)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habits` (
                        `id`, `name`, `description`, `is_archived`, `created_at_epoch_millis`,
                        `category_id`, `icon_key`, `color_key`, `frequency_type`,
                        `weekdays_mask`, `weekly_target_count`, `reminder_minutes_of_day`,
                        `start_date_epoch_day`
                    )
                    VALUES (
                        7, 'Sketching', '20 mins', 0, $createdAtMillis,
                        10, 'star', 'rose', 'DAILY',
                        127, 7, 540, $epochDay
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_completion_logs` (`id`, `habit_id`, `date_epoch_day`, `completed_at_epoch_millis`)
                    VALUES (99, 7, $epochDay, $createdAtMillis)
                    """.trimIndent()
                )
            }
        )

        val migratedRoomDb = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_2_3,
                HabitVaultDatabase.MIGRATION_3_4,
                HabitVaultDatabase.MIGRATION_4_5,
                HabitVaultDatabase.MIGRATION_5_6,
                HabitVaultDatabase.MIGRATION_6_7,
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val categories = migratedRoomDb.habitCategoryDao().observeAllCategories().first()
            assertEquals(2, categories.size)
            assertEquals("check", categories.first { it.id == 1L }.iconKey)
            val customCat = categories.first { it.id == 10L }
            assertEquals("Custom Art", customCat.name)
            assertEquals("star", customCat.iconKey)
            assertEquals("rose", customCat.colorKey)

            val habits = migratedRoomDb.habitDao().observeActiveHabitsWithCategory().first()
            assertEquals(1, habits.size)
            assertEquals("Sketching", habits.first().habit.name)
            assertEquals("Custom Art", habits.first().categoryName)

            val logs = migratedRoomDb.habitCompletionLogDao().observeLogsForHabit(7L).first()
            assertEquals(1, logs.size)
            assertEquals(epochDay, logs.first().dateEpochDay)
        } finally {
            migratedRoomDb.close()
        }
    }

    @Test
    fun migrate3To4AddsRoutinesTableAndPreservesAllHabitsRemindersAndCompletionLogs() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        val epochDay = LocalDate.of(2026, 12, 29).toEpochDay()
        createDatabaseFromExportedSchema(
            version = 3,
            schemaFileName = "3.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `habit_categories` (`id`, `name`, `icon_key`, `color_key`, `sort_order`)
                    VALUES (1, 'General', 'check', 'slate', 0),
                           (2, 'Health', 'heart', 'emerald', 1)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habits` (
                        `id`, `name`, `description`, `is_archived`, `created_at_epoch_millis`,
                        `category_id`, `icon_key`, `color_key`, `frequency_type`,
                        `weekdays_mask`, `weekly_target_count`, `reminder_minutes_of_day`,
                        `start_date_epoch_day`
                    )
                    VALUES (
                        11, 'Morning Walk', '30 min outside', 0, $createdAtMillis,
                        2, 'flame', 'emerald', 'DAILY',
                        127, 7, 450, $epochDay
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_completion_logs` (`id`, `habit_id`, `date_epoch_day`, `completed_at_epoch_millis`)
                    VALUES (501, 11, $epochDay, $createdAtMillis)
                    """.trimIndent()
                )
            }
        )

        val migratedRoomDb = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_3_4,
                HabitVaultDatabase.MIGRATION_4_5,
                HabitVaultDatabase.MIGRATION_5_6,
                HabitVaultDatabase.MIGRATION_6_7,
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val habits = migratedRoomDb.habitDao().observeActiveHabitsWithCategory().first()
            assertEquals(1, habits.size)
            val h = habits.first()
            assertEquals(11L, h.habit.id)
            assertEquals("Morning Walk", h.habit.name)
            assertEquals(450, h.habit.reminderMinutesOfDay)
            assertEquals(null, h.habit.routineId)
            assertEquals(0, h.habit.routineSortOrder)

            // Completion logs must survive the `habits` table rebuild with FK enforcement!
            val logs = migratedRoomDb.habitCompletionLogDao().observeLogsForHabit(11L).first()
            assertEquals(1, logs.size)
            assertEquals(501L, logs.first().id)

            // Verify FK ON DELETE SET NULL when a routine is deleted.
            val routineId = migratedRoomDb.habitRoutineDao().insert(
                com.habitvault.app.data.local.entity.HabitRoutineEntity(
                    name = "Morning",
                    description = "",
                    iconKey = "flame",
                    colorKey = "amber",
                    sortOrder = 0,
                    startTimeMinutes = 360,
                    endTimeMinutes = 540,
                    createdAtEpochMillis = createdAtMillis
                )
            )
            migratedRoomDb.habitDao().updateRoutineAssignment(11L, routineId, 0)
            migratedRoomDb.habitRoutineDao().deleteById(routineId)
            val afterDelete = migratedRoomDb.habitDao().getById(11L)
            assertNotNull(afterDelete)
            assertEquals(null, afterDelete!!.routineId)
        } finally {
            migratedRoomDb.close()
        }
    }

    @Test
    fun migrate4To5AddsProgressEntriesAndPreservesRoutinesHabitsAndLogs() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        val epochDay = LocalDate.of(2026, 12, 29).toEpochDay()
        createDatabaseFromExportedSchema(
            version = 4,
            schemaFileName = "4.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `habit_categories` (`id`, `name`, `icon_key`, `color_key`, `sort_order`)
                    VALUES (1, 'General', 'check', 'slate', 0),
                           (2, 'Health', 'heart', 'emerald', 1)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_routines` (
                        `id`, `name`, `description`, `icon_key`, `color_key`,
                        `sort_order`, `start_time_minutes`, `end_time_minutes`, `created_at_epoch_millis`
                    )
                    VALUES (
                        5, 'Morning Productivity', 'Start strong', 'flame', 'amber',
                        0, 360, 540, $createdAtMillis
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habits` (
                        `id`, `name`, `description`, `is_archived`, `created_at_epoch_millis`,
                        `category_id`, `icon_key`, `color_key`, `frequency_type`,
                        `weekdays_mask`, `weekly_target_count`, `reminder_minutes_of_day`,
                        `start_date_epoch_day`, `routine_id`, `routine_sort_order`
                    )
                    VALUES (
                        21, 'Drink Water', 'Stay hydrated', 0, $createdAtMillis,
                        2, 'heart', 'teal', 'DAILY',
                        127, 7, 480, $epochDay, 5, 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_completion_logs` (`id`, `habit_id`, `date_epoch_day`, `completed_at_epoch_millis`)
                    VALUES (701, 21, $epochDay, $createdAtMillis)
                    """.trimIndent()
                )
            }
        )

        val migratedRoomDb = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_4_5,
                HabitVaultDatabase.MIGRATION_5_6,
                HabitVaultDatabase.MIGRATION_6_7,
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val routines = migratedRoomDb.habitRoutineDao().getAllRoutines()
            assertEquals(1, routines.size)
            assertEquals("Morning Productivity", routines.first().name)

            val habits = migratedRoomDb.habitDao().observeActiveHabitsWithCategory().first()
            assertEquals(1, habits.size)
            val h = habits.first()
            assertEquals(21L, h.habit.id)
            assertEquals("Drink Water", h.habit.name)
            assertEquals(5L, h.habit.routineId)
            assertEquals(0, h.habit.routineSortOrder)
            assertEquals(480, h.habit.reminderMinutesOfDay)
            assertEquals("STANDARD", h.habit.trackingType)
            assertEquals(null, h.habit.targetValueScaled)
            assertEquals("", h.habit.targetUnit)
            assertEquals("", h.habit.targetDescription)

            val logs = migratedRoomDb.habitCompletionLogDao().observeLogsForHabit(21L).first()
            assertEquals(1, logs.size)
            assertEquals(701L, logs.first().id)

            // Verify new `habit_progress_entries` table accepts inserts and cascades on habit delete.
            val entryId = migratedRoomDb.habitProgressEntryDao().insert(
                com.habitvault.app.data.local.entity.HabitProgressEntryEntity(
                    habitId = 21L,
                    dateEpochDay = epochDay,
                    valueScaled = 500_000L,
                    note = "Morning glass",
                    createdAtEpochMillis = createdAtMillis + 5_000L
                )
            )
            assertEquals(500_000L, migratedRoomDb.habitProgressEntryDao().getById(entryId)?.valueScaled)
            migratedRoomDb.habitDao().deleteById(21L)
            assertEquals(null, migratedRoomDb.habitProgressEntryDao().getById(entryId))
        } finally {
            migratedRoomDb.close()
        }
    }

    @Test
    fun migrate5To6AddsIsDemoColumnsAndPreservesAllRecords() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        val epochDay = LocalDate.of(2026, 12, 30).toEpochDay()
        createDatabaseFromExportedSchema(
            version = 5,
            schemaFileName = "5.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `habit_categories` (`id`, `name`, `icon_key`, `color_key`, `sort_order`)
                    VALUES (1, 'General', 'check', 'slate', 0)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_routines` (
                        `id`, `name`, `description`, `icon_key`, `color_key`,
                        `sort_order`, `start_time_minutes`, `end_time_minutes`, `created_at_epoch_millis`
                    )
                    VALUES (3, 'Evening', 'Wind down', 'moon', 'indigo', 0, 1260, 1350, $createdAtMillis)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habits` (
                        `id`, `name`, `description`, `is_archived`, `created_at_epoch_millis`,
                        `category_id`, `icon_key`, `color_key`, `frequency_type`,
                        `weekdays_mask`, `weekly_target_count`, `reminder_minutes_of_day`,
                        `start_date_epoch_day`, `routine_id`, `routine_sort_order`,
                        `tracking_type`, `target_value_scaled`, `target_unit`, `target_description`
                    )
                    VALUES (
                        31, 'Hydrate', 'Water goal', 0, $createdAtMillis,
                        1, 'drop', 'teal', 'DAILY',
                        127, 7, 600, $epochDay, 3, 0,
                        'NUMERIC', 2000000, 'ml', '2L daily'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_progress_entries` (`id`, `habit_id`, `date_epoch_day`, `value_scaled`, `note`, `created_at_epoch_millis`)
                    VALUES (801, 31, $epochDay, 500000, 'Cup', $createdAtMillis)
                    """.trimIndent()
                )
            }
        )

        val migrated = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_5_6,
                HabitVaultDatabase.MIGRATION_6_7,
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val habit = migrated.habitDao().getById(31L)!!
            assertEquals("Hydrate", habit.name)
            assertEquals(false, habit.isDemo)
            assertEquals(2_000_000L, habit.targetValueScaled)

            val routine = migrated.habitRoutineDao().getById(3L)!!
            assertEquals(false, routine.isDemo)

            val cat = migrated.habitCategoryDao().getById(1L)!!
            assertEquals(false, cat.isDemo)

            assertEquals(1, migrated.habitProgressEntryDao().getAllEntries().size)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate6To7PreservesAllV6HabitAndDemoDataAndSeedsFinanceCategories() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        val epochDay = LocalDate.of(2026, 12, 30).toEpochDay()
        createDatabaseFromExportedSchema(
            version = 6,
            schemaFileName = "6.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `habit_categories` (`id`, `name`, `icon_key`, `color_key`, `sort_order`, `is_demo`)
                    VALUES (1, 'General', 'check', 'slate', 0, 0)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habits` (
                        `id`, `name`, `description`, `is_archived`, `created_at_epoch_millis`,
                        `category_id`, `icon_key`, `color_key`, `frequency_type`,
                        `weekdays_mask`, `weekly_target_count`, `reminder_minutes_of_day`,
                        `start_date_epoch_day`, `routine_id`, `routine_sort_order`,
                        `tracking_type`, `target_value_scaled`, `target_unit`, `target_description`, `is_demo`
                    )
                    VALUES (
                        51, 'Morning Run', '5km', 0, $createdAtMillis,
                        1, 'flame', 'emerald', 'DAILY',
                        127, 7, 420, $epochDay, NULL, 0,
                        'STANDARD', NULL, '', '', 0
                    ),
                    (
                        52, 'Demo Walk', 'Sample', 0, $createdAtMillis,
                        1, 'drop', 'teal', 'DAILY',
                        127, 7, NULL, $epochDay, NULL, 0,
                        'STANDARD', NULL, '', '', 1
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `habit_completion_logs` (`id`, `habit_id`, `date_epoch_day`, `completed_at_epoch_millis`)
                    VALUES (901, 51, $epochDay, $createdAtMillis)
                    """.trimIndent()
                )
            }
        )

        val migrated = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_6_7,
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val genuineHabits = migrated.habitDao().getGenuineHabits()
            assertEquals(1, genuineHabits.size)
            assertEquals("Morning Run", genuineHabits.first().name)
            assertEquals(1, migrated.habitDao().countDemoHabits())
            assertEquals(1, migrated.habitCompletionLogDao().getGenuineLogs().size)

            val finCategories = migrated.financeDao().getAllCategories()
            assertEquals(HabitVaultDatabase.DEFAULT_FINANCE_CATEGORIES.size, finCategories.size)
            assertEquals(0, migrated.financeDao().getAllTransactions().size)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate7To8AddsPendingTransactionsAndPreservesAllV7FinanceAndHabitData() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        val epochDay = LocalDate.of(2026, 12, 30).toEpochDay()
        createDatabaseFromExportedSchema(
            version = 7,
            schemaFileName = "7.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `finance_categories` (`id`, `name`, `type`, `icon_key`, `color_key`, `sort_order`, `is_demo`)
                    VALUES (1, 'Food & Dining', 'EXPENSE', 'flame', 'coral', 0, 0)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `transactions` (
                        `id`, `type`, `amount_minor`, `currency_code`, `category_id`,
                        `merchant`, `note`, `payment_method`, `account_last4`,
                        `occurred_date_epoch_day`, `occurred_at_epoch_millis`,
                        `recurring_rule_id`, `recurring_occurrence_day`,
                        `created_at_epoch_millis`, `is_demo`
                    )
                    VALUES (
                        101, 'EXPENSE', 35000, 'INR', 1,
                        'Corner Cafe', 'Coffee', 'UPI', '4821',
                        $epochDay, $createdAtMillis, NULL, NULL,
                        $createdAtMillis, 0
                    )
                    """.trimIndent()
                )
            }
        )

        val migrated = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(
                HabitVaultDatabase.MIGRATION_7_8,
                HabitVaultDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val txs = migrated.financeDao().getAllTransactions()
            assertEquals(1, txs.size)
            assertEquals("Corner Cafe", txs.first().merchant)
            assertEquals(35_000L, txs.first().amountMinor)

            val id1 = migrated.pendingTransactionDao().insertIgnoreDuplicate(
                com.habitvault.app.data.local.entity.PendingTransactionEntity(
                    dedupKey = "hash_abc_123",
                    type = "EXPENSE",
                    amountMinor = 45_000L,
                    merchant = "ABC Store",
                    detectionSource = "NOTIFICATION",
                    sourceApp = "PhonePe",
                    occurredDateEpochDay = epochDay,
                    occurredAtEpochMillis = createdAtMillis,
                    createdAtEpochMillis = createdAtMillis
                )
            )
            val dup = migrated.pendingTransactionDao().insertIgnoreDuplicate(
                com.habitvault.app.data.local.entity.PendingTransactionEntity(
                    dedupKey = "hash_abc_123",
                    type = "EXPENSE",
                    amountMinor = 45_000L,
                    merchant = "ABC Store",
                    detectionSource = "SMS",
                    sourceApp = "SMS (BANK)",
                    occurredDateEpochDay = epochDay,
                    occurredAtEpochMillis = createdAtMillis,
                    createdAtEpochMillis = createdAtMillis
                )
            )
            assertTrue(id1 > 0L)
            assertEquals(-1L, dup)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate8To9AddsGoalDescriptionStatusAndBudgetRolloverPreservingAllV8Data() = runTest {
        val createdAtMillis = 1_767_000_000_000L
        createDatabaseFromExportedSchema(
            version = 8,
            schemaFileName = "8.json",
            seedData = { db ->
                db.execSQL(
                    """
                    INSERT INTO `finance_categories` (`id`, `name`, `type`, `icon_key`, `color_key`, `sort_order`, `is_demo`)
                    VALUES (1, 'Shopping', 'EXPENSE', 'star', 'indigo', 0, 0)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `budgets` (`id`, `year_month`, `category_id`, `limit_minor`, `currency_code`, `alert_threshold_percent`, `is_demo`)
                    VALUES (11, '2026-12', 1, 500000, 'INR', 80, 0)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `savings_goals` (`id`, `name`, `target_minor`, `currency_code`, `target_date_epoch_day`, `icon_key`, `color_key`, `is_archived`, `created_at_epoch_millis`, `is_demo`)
                    VALUES (21, 'Emergency Fund', 15000000, 'INR', NULL, 'heart', 'emerald', 0, $createdAtMillis, 0),
                           (22, 'Old Goal', 500000, 'INR', NULL, 'star', 'slate', 1, $createdAtMillis, 0)
                    """.trimIndent()
                )
            }
        )

        val migrated = Room.databaseBuilder(
            context,
            HabitVaultDatabase::class.java,
            dbFile.absolutePath
        )
            .addMigrations(HabitVaultDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()

        try {
            val budget = migrated.financeDao().getAllBudgets().first()
            assertEquals(500_000L, budget.limitMinor)
            assertEquals(false, budget.rolloverEnabled)

            val goals = migrated.financeDao().getAllSavingsGoals().associateBy { it.id }
            assertEquals("ACTIVE", goals[21L]?.status)
            assertEquals("", goals[21L]?.description)
            assertEquals("ARCHIVED", goals[22L]?.status)
        } finally {
            migrated.close()
        }
    }

    private fun createDatabaseFromExportedSchema(
        version: Int,
        schemaFileName: String,
        seedData: (SupportSQLiteDatabase) -> Unit
    ) {
        val schemaFile = File(
            "schemas/com.habitvault.app.data.local.HabitVaultDatabase/$schemaFileName"
        ).takeIf { it.exists() }
            ?: File("app/schemas/com.habitvault.app.data.local.HabitVaultDatabase/$schemaFileName")

        val schemaJson = JSONObject(schemaFile.readText()).getJSONObject("database")
        val entities = schemaJson.getJSONArray("entities")
        val setupQueries = schemaJson.getJSONArray("setupQueries")

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    for (i in 0 until entities.length()) {
                        val entity = entities.getJSONObject(i)
                        val tableName = entity.getString("tableName")
                        val sql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
                        db.execSQL(sql)
                        val indices = entity.optJSONArray("indices")
                        if (indices != null) {
                            for (j in 0 until indices.length()) {
                                val indexSql = indices.getJSONObject(j)
                                    .getString("createSql")
                                    .replace("\${TABLE_NAME}", tableName)
                                db.execSQL(indexSql)
                            }
                        }
                    }
                    for (i in 0 until setupQueries.length()) {
                        db.execSQL(setupQueries.getString(i))
                    }
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        helper.writableDatabase.apply {
            seedData(this)
            close()
        }
        helper.close()
    }
}
