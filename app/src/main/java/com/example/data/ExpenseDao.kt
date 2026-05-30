package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY dateMillis DESC, id DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    @Query("DELETE FROM expenses")
    suspend fun clearAll()

    // Category queries
    @Query("SELECT * FROM categories")
    fun getAllCategories(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategory(category: CategoryEntity)

    @Delete
    suspend fun deleteCategory(category: CategoryEntity)

    // Budget queries
    @Query("SELECT * FROM budget_estimates ORDER BY plannedDateMillis ASC, id DESC")
    fun getAllBudgetEstimates(): Flow<List<BudgetEstimateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgetEstimate(estimate: BudgetEstimateEntity)

    @Update
    suspend fun updateBudgetEstimate(estimate: BudgetEstimateEntity)

    @Query("DELETE FROM budget_estimates WHERE id = :id")
    suspend fun deleteBudgetEstimateById(id: Long)

    @Query("DELETE FROM budget_estimates")
    suspend fun clearAllBudgetEstimates()
}
