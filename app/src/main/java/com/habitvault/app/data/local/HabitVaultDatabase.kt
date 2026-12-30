package com.habitvault.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.habitvault.app.data.local.dao.FinanceDao
import com.habitvault.app.data.local.dao.HabitCategoryDao
import com.habitvault.app.data.local.dao.HabitCompletionLogDao
import com.habitvault.app.data.local.dao.HabitDao
import com.habitvault.app.data.local.dao.HabitProgressEntryDao
import com.habitvault.app.data.local.dao.HabitRoutineDao
import com.habitvault.app.data.local.dao.PendingTransactionDao
import com.habitvault.app.data.local.entity.BudgetEntity
import com.habitvault.app.data.local.entity.FinanceCategoryEntity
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

@Database(
    entities = [
        HabitCategoryEntity::class,
        HabitRoutineEntity::class,
        HabitEntity::class,
        HabitCompletionLogEntity::class,
        HabitProgressEntryEntity::class,
        FinanceCategoryEntity::class,
        RecurringRuleEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        SavingsContributionEntity::class,
        HabitSavingsRuleEntity::class,
        PendingTransactionEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class HabitVaultDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun habitCategoryDao(): HabitCategoryDao
    abstract fun habitRoutineDao(): HabitRoutineDao
    abstract fun habitCompletionLogDao(): HabitCompletionLogDao
    abstract fun habitProgressEntryDao(): HabitProgressEntryDao
    abstract fun financeDao(): FinanceDao
    abstract fun pendingTransactionDao(): PendingTransactionDao

    companion object {
        private const val DATABASE_NAME = "habitvault.db"

        const val DEFAULT_CATEGORY_ID: Long = 1L

        val DEFAULT_CATEGORIES: List<HabitCategoryEntity> = listOf(
            HabitCategoryEntity(id = 1L, name = "General", iconKey = "check", colorKey = "slate", sortOrder = 0),
            HabitCategoryEntity(id = 2L, name = "Health", iconKey = "heart", colorKey = "emerald", sortOrder = 1),
            HabitCategoryEntity(id = 3L, name = "Fitness", iconKey = "flame", colorKey = "coral", sortOrder = 2),
            HabitCategoryEntity(id = 4L, name = "Focus", iconKey = "bolt", colorKey = "indigo", sortOrder = 3),
            HabitCategoryEntity(id = 5L, name = "Learning", iconKey = "book", colorKey = "blue", sortOrder = 4),
            HabitCategoryEntity(id = 6L, name = "Mindfulness", iconKey = "moon", colorKey = "teal", sortOrder = 5),
            HabitCategoryEntity(id = 7L, name = "Personal", iconKey = "star", colorKey = "amber", sortOrder = 6)
        )

        private fun seedDefaultCategoriesV3(db: SupportSQLiteDatabase) {
            for (category in DEFAULT_CATEGORIES) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `habit_categories` (`id`, `name`, `icon_key`, `color_key`, `sort_order`)
                    VALUES (?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any>(
                        category.id,
                        category.name,
                        category.iconKey,
                        category.colorKey,
                        category.sortOrder
                    )
                )
            }
        }

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_categories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `color_key` TEXT NOT NULL,
                        `sort_order` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_categories_name` ON `habit_categories` (`name`)"
                )
                for (category in DEFAULT_CATEGORIES) {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `habit_categories` (`id`, `name`, `color_key`, `sort_order`)
                        VALUES (?, ?, ?, ?)
                        """.trimIndent(),
                        arrayOf<Any>(category.id, category.name, category.colorKey, category.sortOrder)
                    )
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habits_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `is_archived` INTEGER NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `category_id` INTEGER NOT NULL,
                        `icon_key` TEXT NOT NULL,
                        `color_key` TEXT NOT NULL,
                        `frequency_type` TEXT NOT NULL,
                        `weekdays_mask` INTEGER NOT NULL,
                        `weekly_target_count` INTEGER NOT NULL,
                        `reminder_minutes_of_day` INTEGER,
                        `start_date_epoch_day` INTEGER NOT NULL,
                        FOREIGN KEY(`category_id`) REFERENCES `habit_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO `habits_new` (
                        `id`,
                        `name`,
                        `description`,
                        `is_archived`,
                        `created_at_epoch_millis`,
                        `category_id`,
                        `icon_key`,
                        `color_key`,
                        `frequency_type`,
                        `weekdays_mask`,
                        `weekly_target_count`,
                        `reminder_minutes_of_day`,
                        `start_date_epoch_day`
                    )
                    SELECT
                        `id`,
                        `name`,
                        `description`,
                        `is_archived`,
                        `created_at_epoch_millis`,
                        1,
                        'check',
                        'teal',
                        'DAILY',
                        127,
                        7,
                        NULL,
                        (`created_at_epoch_millis` / 86400000)
                    FROM `habits`
                    """.trimIndent()
                )

                db.execSQL("DROP TABLE `habits`")
                db.execSQL("ALTER TABLE `habits_new` RENAME TO `habits`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_habits_category_id` ON `habits` (`category_id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_habits_is_archived` ON `habits` (`is_archived`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_completion_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `habit_id` INTEGER NOT NULL,
                        `date_epoch_day` INTEGER NOT NULL,
                        `completed_at_epoch_millis` INTEGER NOT NULL,
                        FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_completion_logs_habit_id_date_epoch_day`
                    ON `habit_completion_logs` (`habit_id`, `date_epoch_day`)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `habit_categories` ADD COLUMN `icon_key` TEXT NOT NULL DEFAULT 'star'"
                )
                // Assign friendly icons to the seeded default categories without touching user edits.
                for (category in DEFAULT_CATEGORIES) {
                    db.execSQL(
                        "UPDATE `habit_categories` SET `icon_key` = ? WHERE `id` = ? AND `name` = ?",
                        arrayOf<Any>(category.iconKey, category.id, category.name)
                    )
                }
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_routines` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `icon_key` TEXT NOT NULL,
                        `color_key` TEXT NOT NULL,
                        `sort_order` INTEGER NOT NULL,
                        `start_time_minutes` INTEGER NOT NULL,
                        `end_time_minutes` INTEGER NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_routines_name` ON `habit_routines` (`name`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_habit_routines_sort_order` ON `habit_routines` (`sort_order`)"
                )

                // Temporarily disable FK enforcement so dropping `habits` during rebuild never cascades
                // deletes onto `habit_completion_logs`.
                db.execSQL("PRAGMA foreign_keys = OFF")
                try {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `habits_new` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `is_archived` INTEGER NOT NULL,
                            `created_at_epoch_millis` INTEGER NOT NULL,
                            `category_id` INTEGER NOT NULL,
                            `icon_key` TEXT NOT NULL,
                            `color_key` TEXT NOT NULL,
                            `frequency_type` TEXT NOT NULL,
                            `weekdays_mask` INTEGER NOT NULL,
                            `weekly_target_count` INTEGER NOT NULL,
                            `reminder_minutes_of_day` INTEGER,
                            `start_date_epoch_day` INTEGER NOT NULL,
                            `routine_id` INTEGER,
                            `routine_sort_order` INTEGER NOT NULL DEFAULT 0,
                            FOREIGN KEY(`category_id`) REFERENCES `habit_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                            FOREIGN KEY(`routine_id`) REFERENCES `habit_routines`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                        )
                        """.trimIndent()
                    )

                    db.execSQL(
                        """
                        INSERT INTO `habits_new` (
                            `id`,
                            `name`,
                            `description`,
                            `is_archived`,
                            `created_at_epoch_millis`,
                            `category_id`,
                            `icon_key`,
                            `color_key`,
                            `frequency_type`,
                            `weekdays_mask`,
                            `weekly_target_count`,
                            `reminder_minutes_of_day`,
                            `start_date_epoch_day`,
                            `routine_id`,
                            `routine_sort_order`
                        )
                        SELECT
                            `id`,
                            `name`,
                            `description`,
                            `is_archived`,
                            `created_at_epoch_millis`,
                            `category_id`,
                            `icon_key`,
                            `color_key`,
                            `frequency_type`,
                            `weekdays_mask`,
                            `weekly_target_count`,
                            `reminder_minutes_of_day`,
                            `start_date_epoch_day`,
                            NULL,
                            0
                        FROM `habits`
                        """.trimIndent()
                    )

                    db.execSQL("DROP TABLE `habits`")
                    db.execSQL("ALTER TABLE `habits_new` RENAME TO `habits`")
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_habits_category_id` ON `habits` (`category_id`)"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_habits_is_archived` ON `habits` (`is_archived`)"
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_habits_routine_id` ON `habits` (`routine_id`)"
                    )
                } finally {
                    db.execSQL("PRAGMA foreign_keys = ON")
                }
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `habits` ADD COLUMN `tracking_type` TEXT NOT NULL DEFAULT 'STANDARD'"
                )
                db.execSQL(
                    "ALTER TABLE `habits` ADD COLUMN `target_value_scaled` INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE `habits` ADD COLUMN `target_unit` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE `habits` ADD COLUMN `target_description` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_progress_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `habit_id` INTEGER NOT NULL,
                        `date_epoch_day` INTEGER NOT NULL,
                        `value_scaled` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_habit_progress_entries_habit_id` ON `habit_progress_entries` (`habit_id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_habit_progress_entries_habit_id_date_epoch_day` ON `habit_progress_entries` (`habit_id`, `date_epoch_day`)"
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `is_demo` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `habit_routines` ADD COLUMN `is_demo` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `habit_categories` ADD COLUMN `is_demo` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val DEFAULT_FINANCE_CATEGORIES: List<FinanceCategoryEntity> = listOf(
            // Expense categories
            FinanceCategoryEntity(id = 1L, name = "Food & Dining", type = "EXPENSE", iconKey = "flame", colorKey = "coral", sortOrder = 0),
            FinanceCategoryEntity(id = 2L, name = "Groceries", type = "EXPENSE", iconKey = "drop", colorKey = "emerald", sortOrder = 1),
            FinanceCategoryEntity(id = 3L, name = "Transport", type = "EXPENSE", iconKey = "bolt", colorKey = "blue", sortOrder = 2),
            FinanceCategoryEntity(id = 4L, name = "Bills & Rent", type = "EXPENSE", iconKey = "check", colorKey = "amber", sortOrder = 3),
            FinanceCategoryEntity(id = 5L, name = "Shopping", type = "EXPENSE", iconKey = "star", colorKey = "indigo", sortOrder = 4),
            FinanceCategoryEntity(id = 6L, name = "Health", type = "EXPENSE", iconKey = "heart", colorKey = "rose", sortOrder = 5),
            FinanceCategoryEntity(id = 7L, name = "Subscriptions", type = "EXPENSE", iconKey = "moon", colorKey = "teal", sortOrder = 6),
            FinanceCategoryEntity(id = 8L, name = "Other Expense", type = "EXPENSE", iconKey = "check", colorKey = "slate", sortOrder = 7),
            // Income categories
            FinanceCategoryEntity(id = 9L, name = "Salary", type = "INCOME", iconKey = "star", colorKey = "emerald", sortOrder = 0),
            FinanceCategoryEntity(id = 10L, name = "Freelance", type = "INCOME", iconKey = "bolt", colorKey = "teal", sortOrder = 1),
            FinanceCategoryEntity(id = 11L, name = "Bonus & Gift", type = "INCOME", iconKey = "flame", colorKey = "amber", sortOrder = 2),
            FinanceCategoryEntity(id = 12L, name = "Other Income", type = "INCOME", iconKey = "check", colorKey = "blue", sortOrder = 3)
        )

        private fun seedDefaultFinanceCategories(db: SupportSQLiteDatabase) {
            for (c in DEFAULT_FINANCE_CATEGORIES) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `finance_categories` (`id`, `name`, `type`, `icon_key`, `color_key`, `sort_order`, `is_demo`)
                    VALUES (?, ?, ?, ?, ?, ?, 0)
                    """.trimIndent(),
                    arrayOf<Any>(c.id, c.name, c.type, c.iconKey, c.colorKey, c.sortOrder)
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `finance_categories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `icon_key` TEXT NOT NULL,
                        `color_key` TEXT NOT NULL,
                        `sort_order` INTEGER NOT NULL,
                        `is_demo` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_finance_categories_name_type` ON `finance_categories` (`name`, `type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_finance_categories_sort_order` ON `finance_categories` (`sort_order`)")
                seedDefaultFinanceCategories(db)

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `amount_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `category_id` INTEGER NOT NULL,
                        `payment_method` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `interval_count` INTEGER NOT NULL DEFAULT 1,
                        `start_date_epoch_day` INTEGER NOT NULL,
                        `next_occurrence_epoch_day` INTEGER NOT NULL,
                        `end_date_epoch_day` INTEGER,
                        `status` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `is_demo` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`category_id`) REFERENCES `finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_category_id` ON `recurring_rules` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_status` ON `recurring_rules` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_next_occurrence_epoch_day` ON `recurring_rules` (`next_occurrence_epoch_day`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `category_id` INTEGER,
                        `merchant` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `payment_method` TEXT NOT NULL,
                        `account_last4` TEXT NOT NULL,
                        `occurred_date_epoch_day` INTEGER NOT NULL,
                        `occurred_at_epoch_millis` INTEGER NOT NULL,
                        `recurring_rule_id` INTEGER,
                        `recurring_occurrence_day` INTEGER,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `is_demo` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`category_id`) REFERENCES `finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`recurring_rule_id`) REFERENCES `recurring_rules`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_category_id` ON `transactions` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_occurred_date_epoch_day` ON `transactions` (`occurred_date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type` ON `transactions` (`type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_is_demo` ON `transactions` (`is_demo`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_recurring_rule_id_recurring_occurrence_day` ON `transactions` (`recurring_rule_id`, `recurring_occurrence_day`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budgets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `year_month` TEXT NOT NULL,
                        `category_id` INTEGER,
                        `limit_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `alert_threshold_percent` INTEGER NOT NULL DEFAULT 80,
                        `is_demo` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`category_id`) REFERENCES `finance_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_category_id` ON `budgets` (`category_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_year_month` ON `budgets` (`year_month`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_year_month_category_id_is_demo` ON `budgets` (`year_month`, `category_id`, `is_demo`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `target_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `target_date_epoch_day` INTEGER,
                        `icon_key` TEXT NOT NULL,
                        `color_key` TEXT NOT NULL,
                        `is_archived` INTEGER NOT NULL DEFAULT 0,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `is_demo` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_is_archived` ON `savings_goals` (`is_archived`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_goals_is_demo` ON `savings_goals` (`is_demo`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `savings_contributions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goal_id` INTEGER NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `date_epoch_day` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `source_habit_id` INTEGER,
                        `source_rule_id` INTEGER,
                        `status` TEXT NOT NULL DEFAULT 'CONFIRMED',
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `is_demo` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`goal_id`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`source_habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_contributions_goal_id` ON `savings_contributions` (`goal_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_contributions_source_habit_id` ON `savings_contributions` (`source_habit_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_savings_contributions_date_epoch_day` ON `savings_contributions` (`date_epoch_day`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_savings_contributions_source_rule_id_source_habit_id_date_epoch_day` ON `savings_contributions` (`source_rule_id`, `source_habit_id`, `date_epoch_day`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `habit_savings_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `habit_id` INTEGER NOT NULL,
                        `goal_id` INTEGER NOT NULL,
                        `trigger_type` TEXT NOT NULL,
                        `amount_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `requires_confirmation` INTEGER NOT NULL DEFAULT 1,
                        `is_enabled` INTEGER NOT NULL DEFAULT 1,
                        `is_demo` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`goal_id`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_savings_rules_habit_id` ON `habit_savings_rules` (`habit_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_savings_rules_goal_id` ON `habit_savings_rules` (`goal_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_savings_rules_is_enabled` ON `habit_savings_rules` (`is_enabled`)")
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_transactions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dedup_key` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `amount_minor` INTEGER NOT NULL,
                        `currency_code` TEXT NOT NULL DEFAULT 'INR',
                        `merchant` TEXT NOT NULL,
                        `suggested_category_id` INTEGER,
                        `payment_method` TEXT NOT NULL,
                        `account_last4` TEXT NOT NULL,
                        `reference_id` TEXT,
                        `detection_source` TEXT NOT NULL,
                        `source_app` TEXT NOT NULL,
                        `source_package` TEXT NOT NULL,
                        `confidence` TEXT NOT NULL,
                        `duplicate_hint` TEXT,
                        `occurred_date_epoch_day` INTEGER NOT NULL,
                        `occurred_at_epoch_millis` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `created_at_epoch_millis` INTEGER NOT NULL,
                        `is_demo` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_transactions_dedup_key` ON `pending_transactions` (`dedup_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_transactions_status` ON `pending_transactions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_transactions_occurred_date_epoch_day` ON `pending_transactions` (`occurred_date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_transactions_reference_id` ON `pending_transactions` (`reference_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_transactions_is_demo` ON `pending_transactions` (`is_demo`)")
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `budgets` ADD COLUMN `rollover_enabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'ACTIVE'")
                db.execSQL("UPDATE `savings_goals` SET `status` = 'ARCHIVED' WHERE `is_archived` = 1")
            }
        }

        val SEED_CALLBACK: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedDefaultCategoriesV3(db)
                seedDefaultFinanceCategories(db)
            }
        }

        fun create(context: Context): HabitVaultDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                HabitVaultDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9
                )
                .addCallback(SEED_CALLBACK)
                .build()
        }
    }
}
