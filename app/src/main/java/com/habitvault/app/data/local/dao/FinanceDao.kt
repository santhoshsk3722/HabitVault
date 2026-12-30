package com.habitvault.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.habitvault.app.data.local.entity.BudgetEntity
import com.habitvault.app.data.local.entity.FinanceCategoryEntity
import com.habitvault.app.data.local.entity.HabitSavingsRuleEntity
import com.habitvault.app.data.local.entity.RecurringRuleEntity
import com.habitvault.app.data.local.entity.SavingsContributionEntity
import com.habitvault.app.data.local.entity.SavingsGoalEntity
import com.habitvault.app.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
    // Categories
    @Query("SELECT * FROM finance_categories ORDER BY type ASC, sort_order ASC, name ASC")
    fun observeCategories(): Flow<List<FinanceCategoryEntity>>

    @Query("SELECT * FROM finance_categories ORDER BY id ASC")
    suspend fun getAllCategories(): List<FinanceCategoryEntity>

    @Query("SELECT * FROM finance_categories WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineCategories(): List<FinanceCategoryEntity>

    @Query("SELECT * FROM finance_categories WHERE LOWER(name) = LOWER(:name) AND type = :type LIMIT 1")
    suspend fun getCategoryByNameAndType(name: String, type: String): FinanceCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(items: List<FinanceCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategoriesStrict(items: List<FinanceCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(item: FinanceCategoryEntity): Long

    @Query("DELETE FROM finance_categories WHERE is_demo = 1 AND id NOT IN (SELECT DISTINCT category_id FROM transactions WHERE category_id IS NOT NULL) AND id NOT IN (SELECT DISTINCT category_id FROM recurring_rules) AND id NOT IN (SELECT DISTINCT category_id FROM budgets WHERE category_id IS NOT NULL)")
    suspend fun deleteUnusedDemoCategories(): Int

    @Query("DELETE FROM finance_categories")
    suspend fun deleteAllCategories()

    // Transactions
    @Query("SELECT * FROM transactions ORDER BY occurred_date_epoch_day DESC, occurred_at_epoch_millis DESC, id DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY id ASC")
    suspend fun getAllTransactions(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionById(id: Long): TransactionEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE is_demo = 1")
    suspend fun countDemoTransactions(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(item: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionIgnoreDuplicate(item: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransactionsStrict(items: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(item: TransactionEntity): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long): Int

    @Query("DELETE FROM transactions WHERE is_demo = 1")
    suspend fun deleteDemoTransactions(): Int

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    // Budgets
    @Query("SELECT * FROM budgets ORDER BY year_month DESC, category_id ASC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineBudgets(): List<BudgetEntity>

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    suspend fun getAllBudgets(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE year_month = :yearMonth AND ((:categoryId IS NULL AND category_id IS NULL) OR category_id = :categoryId) AND is_demo = :isDemo LIMIT 1")
    suspend fun findBudget(yearMonth: String, categoryId: Long?, isDemo: Boolean = false): BudgetEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBudget(item: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertBudgetsStrict(items: List<BudgetEntity>)

    @Update
    suspend fun updateBudget(item: BudgetEntity): Int

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteBudgetById(id: Long): Int

    @Query("DELETE FROM budgets WHERE is_demo = 1")
    suspend fun deleteDemoBudgets(): Int

    @Query("DELETE FROM budgets")
    suspend fun deleteAllBudgets()

    // Recurring Rules
    @Query("SELECT * FROM recurring_rules ORDER BY status ASC, next_occurrence_epoch_day ASC")
    fun observeRecurringRules(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE status = 'ACTIVE' AND is_demo = 0 AND next_occurrence_epoch_day <= :upToEpochDay")
    suspend fun getDueActiveGenuineRules(upToEpochDay: Long): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineRecurringRules(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules ORDER BY id ASC")
    suspend fun getAllRecurringRules(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getRecurringRuleById(id: Long): RecurringRuleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecurringRule(item: RecurringRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecurringRulesStrict(items: List<RecurringRuleEntity>)

    @Update
    suspend fun updateRecurringRule(item: RecurringRuleEntity): Int

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteRecurringRuleById(id: Long): Int

    @Query("DELETE FROM recurring_rules WHERE is_demo = 1")
    suspend fun deleteDemoRecurringRules(): Int

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAllRecurringRules()

    // Savings Goals
    @Query("SELECT * FROM savings_goals ORDER BY is_archived ASC, created_at_epoch_millis DESC")
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineSavingsGoals(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals ORDER BY id ASC")
    suspend fun getAllSavingsGoals(): List<SavingsGoalEntity>

    @Query("SELECT COUNT(*) FROM savings_goals WHERE is_demo = 1")
    suspend fun countDemoSavingsGoals(): Int

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getSavingsGoalById(id: Long): SavingsGoalEntity?

    @Query("SELECT * FROM savings_contributions WHERE id = :id LIMIT 1")
    suspend fun getSavingsContributionById(id: Long): SavingsContributionEntity?

    @Update
    suspend fun updateSavingsContribution(item: SavingsContributionEntity): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSavingsGoal(item: SavingsGoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSavingsGoalsStrict(items: List<SavingsGoalEntity>)

    @Update
    suspend fun updateSavingsGoal(item: SavingsGoalEntity): Int

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteSavingsGoalById(id: Long): Int

    @Query("DELETE FROM savings_goals WHERE is_demo = 1")
    suspend fun deleteDemoSavingsGoals(): Int

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAllSavingsGoals()

    // Savings Contributions
    @Query("SELECT * FROM savings_contributions ORDER BY date_epoch_day DESC, created_at_epoch_millis DESC")
    fun observeSavingsContributions(): Flow<List<SavingsContributionEntity>>

    @Query("SELECT * FROM savings_contributions WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineSavingsContributions(): List<SavingsContributionEntity>

    @Query("SELECT * FROM savings_contributions ORDER BY id ASC")
    suspend fun getAllSavingsContributions(): List<SavingsContributionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSavingsContribution(item: SavingsContributionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSavingsContributionIgnoreDuplicate(item: SavingsContributionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSavingsContributionsStrict(items: List<SavingsContributionEntity>)

    @Query("UPDATE savings_contributions SET status = :status WHERE id = :id")
    suspend fun updateContributionStatus(id: Long, status: String): Int

    @Query("DELETE FROM savings_contributions WHERE id = :id")
    suspend fun deleteSavingsContributionById(id: Long): Int

    @Query("DELETE FROM savings_contributions WHERE is_demo = 1")
    suspend fun deleteDemoSavingsContributions(): Int

    @Query("DELETE FROM savings_contributions")
    suspend fun deleteAllSavingsContributions()

    // Habit Savings Rules
    @Query("SELECT * FROM habit_savings_rules ORDER BY id DESC")
    fun observeHabitSavingsRules(): Flow<List<HabitSavingsRuleEntity>>

    @Query("SELECT * FROM habit_savings_rules WHERE habit_id = :habitId AND is_enabled = 1 AND is_demo = 0")
    suspend fun getEnabledRulesForHabit(habitId: Long): List<HabitSavingsRuleEntity>

    @Query("SELECT * FROM habit_savings_rules WHERE is_demo = 0 ORDER BY id ASC")
    suspend fun getGenuineHabitSavingsRules(): List<HabitSavingsRuleEntity>

    @Query("SELECT * FROM habit_savings_rules ORDER BY id ASC")
    suspend fun getAllHabitSavingsRules(): List<HabitSavingsRuleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHabitSavingsRule(item: HabitSavingsRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertHabitSavingsRulesStrict(items: List<HabitSavingsRuleEntity>)

    @Query("UPDATE habit_savings_rules SET is_enabled = :enabled WHERE id = :id")
    suspend fun setHabitSavingsRuleEnabled(id: Long, enabled: Boolean): Int

    @Query("DELETE FROM habit_savings_rules WHERE id = :id")
    suspend fun deleteHabitSavingsRuleById(id: Long): Int

    @Query("DELETE FROM habit_savings_rules WHERE is_demo = 1")
    suspend fun deleteDemoHabitSavingsRules(): Int

    @Query("DELETE FROM habit_savings_rules")
    suspend fun deleteAllHabitSavingsRules()
}
