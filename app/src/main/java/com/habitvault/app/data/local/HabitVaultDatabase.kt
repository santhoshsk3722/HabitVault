package com.habitvault.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.habitvault.app.data.local.dao.HabitCategoryDao
import com.habitvault.app.data.local.dao.HabitCompletionLogDao
import com.habitvault.app.data.local.dao.HabitDao
import com.habitvault.app.data.local.dao.HabitProgressEntryDao
import com.habitvault.app.data.local.dao.HabitRoutineDao
import com.habitvault.app.data.local.entity.HabitCategoryEntity
import com.habitvault.app.data.local.entity.HabitCompletionLogEntity
import com.habitvault.app.data.local.entity.HabitEntity
import com.habitvault.app.data.local.entity.HabitProgressEntryEntity
import com.habitvault.app.data.local.entity.HabitRoutineEntity

@Database(
    entities = [
        HabitCategoryEntity::class,
        HabitRoutineEntity::class,
        HabitEntity::class,
        HabitCompletionLogEntity::class,
        HabitProgressEntryEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class HabitVaultDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun habitCategoryDao(): HabitCategoryDao
    abstract fun habitRoutineDao(): HabitRoutineDao
    abstract fun habitCompletionLogDao(): HabitCompletionLogDao
    abstract fun habitProgressEntryDao(): HabitProgressEntryDao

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

        val SEED_CALLBACK: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedDefaultCategoriesV3(db)
            }
        }

        fun create(context: Context): HabitVaultDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                HabitVaultDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .addCallback(SEED_CALLBACK)
                .build()
        }
    }
}
