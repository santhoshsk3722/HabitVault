package com.habitvault.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "finance_categories",
    indices = [
        Index(value = ["name", "type"], unique = true),
        Index(value = ["sort_order"])
    ]
)
data class FinanceCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    /** INCOME or EXPENSE */
    val type: String,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "color_key") val colorKey: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(
            entity = FinanceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["status"]),
        Index(value = ["next_occurrence_epoch_day"])
    ]
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** INCOME or EXPENSE */
    val type: String,
    val title: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "payment_method") val paymentMethod: String = "UPI",
    /** DAILY, WEEKLY, MONTHLY, YEARLY */
    val frequency: String,
    @ColumnInfo(name = "interval_count", defaultValue = "1") val intervalCount: Int = 1,
    @ColumnInfo(name = "start_date_epoch_day") val startDateEpochDay: Long,
    @ColumnInfo(name = "next_occurrence_epoch_day") val nextOccurrenceEpochDay: Long,
    @ColumnInfo(name = "end_date_epoch_day") val endDateEpochDay: Long? = null,
    /** ACTIVE, PAUSED, CANCELLED */
    val status: String = "ACTIVE",
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = FinanceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = RecurringRuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["recurring_rule_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["occurred_date_epoch_day"]),
        Index(value = ["type"]),
        Index(value = ["is_demo"]),
        Index(value = ["recurring_rule_id", "recurring_occurrence_day"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** INCOME, EXPENSE, REFUND, TRANSFER */
    val type: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    val merchant: String = "",
    val note: String = "",
    @ColumnInfo(name = "payment_method") val paymentMethod: String = "UPI",
    @ColumnInfo(name = "account_last4") val accountLast4: String = "",
    @ColumnInfo(name = "occurred_date_epoch_day") val occurredDateEpochDay: Long,
    @ColumnInfo(name = "occurred_at_epoch_millis") val occurredAtEpochMillis: Long,
    @ColumnInfo(name = "recurring_rule_id") val recurringRuleId: Long? = null,
    @ColumnInfo(name = "recurring_occurrence_day") val recurringOccurrenceDay: Long? = null,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = FinanceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["category_id"]),
        Index(value = ["year_month"]),
        Index(value = ["year_month", "category_id", "is_demo"], unique = true)
    ]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** Format: YYYY-MM */
    @ColumnInfo(name = "year_month") val yearMonth: String,
    /** Null = overall monthly budget */
    @ColumnInfo(name = "category_id") val categoryId: Long? = null,
    @ColumnInfo(name = "limit_minor") val limitMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    @ColumnInfo(name = "alert_threshold_percent", defaultValue = "80") val alertThresholdPercent: Int = 80,
    @ColumnInfo(name = "rollover_enabled", defaultValue = "0") val rolloverEnabled: Boolean = false,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "savings_goals",
    indices = [Index(value = ["is_archived"]), Index(value = ["is_demo"])]
)
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(defaultValue = "''") val description: String = "",
    @ColumnInfo(name = "target_minor") val targetMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    @ColumnInfo(name = "target_date_epoch_day") val targetDateEpochDay: Long? = null,
    @ColumnInfo(name = "icon_key") val iconKey: String = "star",
    @ColumnInfo(name = "color_key") val colorKey: String = "emerald",
    /** ACTIVE, PAUSED, COMPLETED, ARCHIVED */
    @ColumnInfo(defaultValue = "'ACTIVE'") val status: String = "ACTIVE",
    @ColumnInfo(name = "is_archived", defaultValue = "0") val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "savings_contributions",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["source_habit_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["goal_id"]),
        Index(value = ["source_habit_id"]),
        Index(value = ["date_epoch_day"]),
        Index(value = ["source_rule_id", "source_habit_id", "date_epoch_day"], unique = true)
    ]
)
data class SavingsContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "goal_id") val goalId: Long,
    /** CONTRIBUTION, WITHDRAWAL, HABIT_REWARD */
    val type: String,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    @ColumnInfo(name = "date_epoch_day") val dateEpochDay: Long,
    val note: String = "",
    @ColumnInfo(name = "source_habit_id") val sourceHabitId: Long? = null,
    @ColumnInfo(name = "source_rule_id") val sourceRuleId: Long? = null,
    /** CONFIRMED or PENDING (habit reward awaiting user approval) */
    @ColumnInfo(defaultValue = "'CONFIRMED'") val status: String = "CONFIRMED",
    @ColumnInfo(name = "created_at_epoch_millis") val createdAtEpochMillis: Long,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "habit_savings_rules",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["habit_id"]),
        Index(value = ["goal_id"]),
        Index(value = ["is_enabled"])
    ]
)
data class HabitSavingsRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "habit_id") val habitId: Long,
    @ColumnInfo(name = "goal_id") val goalId: Long,
    /** DAILY_COMPLETION or WEEKLY_TARGET */
    @ColumnInfo(name = "trigger_type") val triggerType: String = "DAILY_COMPLETION",
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'") val currencyCode: String = "INR",
    @ColumnInfo(name = "requires_confirmation", defaultValue = "1") val requiresConfirmation: Boolean = true,
    @ColumnInfo(name = "is_enabled", defaultValue = "1") val isEnabled: Boolean = true,
    @ColumnInfo(name = "is_demo", defaultValue = "0") val isDemo: Boolean = false
)
