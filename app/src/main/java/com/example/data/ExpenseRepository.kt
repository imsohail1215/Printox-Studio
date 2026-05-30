package com.example.data

import kotlinx.coroutines.flow.Flow

class ExpenseRepository(private val expenseDao: ExpenseDao) {
    val allExpenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()
    val allCategories: Flow<List<CategoryEntity>> = expenseDao.getAllCategories()
    val allBudgetEstimates: Flow<List<BudgetEstimateEntity>> = expenseDao.getAllBudgetEstimates()

    suspend fun insert(expense: ExpenseEntity) {
        expenseDao.insertExpense(expense)
    }

    suspend fun update(expense: ExpenseEntity) {
        expenseDao.updateExpense(expense)
    }

    suspend fun delete(expense: ExpenseEntity) {
        expenseDao.deleteExpense(expense)
    }

    suspend fun deleteById(id: Long) {
        expenseDao.deleteExpenseById(id)
    }

    suspend fun clearAll() {
        expenseDao.clearAll()
    }

    // Category methods
    suspend fun insertCategory(category: CategoryEntity) {
        expenseDao.insertCategory(category)
    }

    suspend fun deleteCategory(category: CategoryEntity) {
        expenseDao.deleteCategory(category)
    }

    // Budget estimate methods
    suspend fun insertBudgetEstimate(estimate: BudgetEstimateEntity) {
        expenseDao.insertBudgetEstimate(estimate)
    }

    suspend fun updateBudgetEstimate(estimate: BudgetEstimateEntity) {
        expenseDao.updateBudgetEstimate(estimate)
    }

    suspend fun deleteBudgetEstimateById(id: Long) {
        expenseDao.deleteBudgetEstimateById(id)
    }

    suspend fun clearAllBudgetEstimates() {
        expenseDao.clearAllBudgetEstimates()
    }
}
