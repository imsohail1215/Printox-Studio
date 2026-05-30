package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ExpenseEntity
import com.example.data.ExpenseRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

enum class Timeframe {
    ALL, TODAY, THIS_WEEK, THIS_MONTH
}

data class TransactionSummary(
    val totalBalance: Double,
    val totalCredit: Double,
    val totalDebit: Double,
    val totalSavings: Double,
    val avgDailyExpense: Double
)

data class CategorySummary(
    val category: String,
    val amount: Double,
    val percentage: Float,
    val isDebit: Boolean
)

data class DatedGroup(
    val dateLabel: String,
    val expenses: List<ExpenseEntity>,
    val totalDebitOfDay: Double,
    val totalCreditOfDay: Double
)

data class WeeklyReportBar(
    val dayName: String, // e.g., "Mon", "Tue"
    val dateLabel: String,
    val amount: Double,
    val percentage: Float
)

data class ExpenseUiState(
    val transactions: List<ExpenseEntity> = emptyList(),
    val summary: TransactionSummary = TransactionSummary(0.0, 0.0, 0.0, 0.0, 0.0),
    val categorySummaries: List<CategorySummary> = emptyList(),
    val datedGroups: List<DatedGroup> = emptyList(),
    val weeklyReport: List<WeeklyReportBar> = emptyList(),
    val selectedTimeframe: Timeframe = Timeframe.ALL,
    val searchQuery: String = ""
)

class ExpenseViewModel(private val repository: ExpenseRepository) : ViewModel() {

    private val _selectedTimeframe = MutableStateFlow(Timeframe.ALL)
    val selectedTimeframe = _selectedTimeframe.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    // Base flow of all expenses
    val allExpenses = repository.allExpenses

    // Computed state
    val uiState: StateFlow<ExpenseUiState> = combine(
        allExpenses,
        _selectedTimeframe,
        _searchQuery
    ) { expenses, timeframe, query ->
        
        // 1. Apply search query & timeframe filter
        val now = Calendar.getInstance()
        val filtered = expenses.filter {
            val matchesQuery = it.title.contains(query, ignoreCase = true) ||
                    it.category.contains(query, ignoreCase = true) ||
                    it.notes.contains(query, ignoreCase = true)
            
            if (!matchesQuery) return@filter false
            
            val itemCal = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            when (timeframe) {
                Timeframe.ALL -> true
                Timeframe.TODAY -> {
                    itemCal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                            itemCal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
                }
                Timeframe.THIS_WEEK -> {
                    itemCal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                            itemCal.get(Calendar.WEEK_OF_YEAR) == now.get(Calendar.WEEK_OF_YEAR)
                }
                Timeframe.THIS_MONTH -> {
                    itemCal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                            itemCal.get(Calendar.MONTH) == now.get(Calendar.MONTH)
                }
            }
        }

        // 2. Compute summary for the current filtered list
        val totalCredit = filtered.filter { it.type == "CREDIT" }.sumOf { it.amount }
        val totalDebit = filtered.filter { it.type == "DEBIT" }.sumOf { it.amount }
        val balance = totalCredit - totalDebit
        val savings = if (balance > 0) balance else 0.0

        // Avg daily expense: total debit divided by number of unique days of debits in the active timeframe
        val uniqueDaysCount = filtered
            .filter { it.type == "DEBIT" }
            .map { 
                val cal = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
            }
            .distinct()
            .size
            .coerceAtLeast(1)
        val avgDaily = totalDebit / uniqueDaysCount

        val summary = TransactionSummary(
            totalBalance = balance,
            totalCredit = totalCredit,
            totalDebit = totalDebit,
            totalSavings = savings,
            avgDailyExpense = avgDaily
        )

        // 3. Category Summaries (only for DEBITS)
        val debitGrouped = filtered.filter { it.type == "DEBIT" }.groupBy { it.category }
        val totalDebitsSum = if (totalDebit > 0) totalDebit else 1.0
        val categoryList = debitGrouped.map { (cat, items) ->
            val sum = items.sumOf { it.amount }
            CategorySummary(
                category = cat,
                amount = sum,
                percentage = (sum / totalDebitsSum).toFloat(),
                isDebit = true
            )
        }.sortedByDescending { it.amount }

        // 4. Grouped by Date Report
        val df = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault())
        val groupedByDate = filtered.groupBy {
            val cal = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            df.format(cal.time)
        }.map { (dateStr, items) ->
            val dayDebit = items.filter { it.type == "DEBIT" }.sumOf { it.amount }
            val dayCredit = items.filter { it.type == "CREDIT" }.sumOf { it.amount }
            DatedGroup(
                dateLabel = dateStr,
                expenses = items,
                totalDebitOfDay = dayDebit,
                totalCreditOfDay = dayCredit
            )
        }

        // 5. Weekly Trend Report (Last 7 Days)
        val weeklyBars = mutableListOf<WeeklyReportBar>()
        val barDf = SimpleDateFormat("E", Locale.getDefault()) // "Mon", "Tue"
        val barDateLabelDf = SimpleDateFormat("d MMM", Locale.getDefault())
        
        val maxAmountMap = mutableMapOf<String, Double>()
        // Initialize last 7 days
        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val dateStrKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
            
            val dayDebits = expenses.filter {
                it.type == "DEBIT" && {
                    val itemC = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
                    "${itemC.get(Calendar.YEAR)}-${itemC.get(Calendar.DAY_OF_YEAR)}" == dateStrKey
                }()
            }.sumOf { it.amount }
            
            maxAmountMap[dateStrKey] = dayDebits
        }
        val overallMax = maxAmountMap.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        
        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val dateStrKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
            val amt = maxAmountMap[dateStrKey] ?: 0.0
            weeklyBars.add(
                WeeklyReportBar(
                    dayName = barDf.format(cal.time),
                    dateLabel = barDateLabelDf.format(cal.time),
                    amount = amt,
                    percentage = (amt / overallMax).toFloat()
                )
            )
        }

        ExpenseUiState(
            transactions = filtered,
            summary = summary,
            categorySummaries = categoryList,
            datedGroups = groupedByDate,
            weeklyReport = weeklyBars,
            selectedTimeframe = timeframe,
            searchQuery = query
        )
    }
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ExpenseUiState()
    )

    val budgetEstimates: StateFlow<List<com.example.data.BudgetEstimateEntity>> = repository.allBudgetEstimates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val customCategories: StateFlow<List<com.example.data.CategoryEntity>> = repository.allCategories
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun changeTimeframe(timeframe: Timeframe) {
        _selectedTimeframe.value = timeframe
    }

    fun changeSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun addTransaction(title: String, amount: Double, type: String, category: String, dateMillis: Long, notes: String) {
        viewModelScope.launch {
            repository.insert(
                ExpenseEntity(
                    title = title,
                    amount = amount,
                    type = type,
                    category = category,
                    dateMillis = dateMillis,
                    notes = notes
                )
            )
        }
    }

    fun deleteTransaction(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.delete(expense)
        }
    }

    fun deleteTransactionById(id: Long) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    // Custom categories methods
    fun addCategory(name: String, type: String) {
        viewModelScope.launch {
            repository.insertCategory(com.example.data.CategoryEntity(name, type))
        }
    }

    fun deleteCategory(category: com.example.data.CategoryEntity) {
        viewModelScope.launch {
            repository.deleteCategory(category)
        }
    }

    // Budget estimate methods
    fun addBudgetEstimate(title: String, estimatedAmount: Double, category: String, notes: String, plannedDateMillis: Long) {
        viewModelScope.launch {
            repository.insertBudgetEstimate(
                com.example.data.BudgetEstimateEntity(
                    title = title,
                    estimatedAmount = estimatedAmount,
                    category = category,
                    notes = notes,
                    plannedDateMillis = plannedDateMillis,
                    isConverted = false
                )
            )
        }
    }

    fun convertBudgetToExpense(estimate: com.example.data.BudgetEstimateEntity) {
        viewModelScope.launch {
            // Mark as converted
            repository.updateBudgetEstimate(estimate.copy(isConverted = true))
            // Insert into expenses
            repository.insert(
                ExpenseEntity(
                    title = estimate.title,
                    amount = estimate.estimatedAmount,
                    type = "DEBIT",
                    category = estimate.category,
                    dateMillis = System.currentTimeMillis(),
                    notes = if (estimate.notes.isNotEmpty()) "${estimate.notes} (Budget Active)" else "Budget Active Expense"
                )
            )
        }
    }

    fun deleteBudgetEstimate(id: Long) {
        viewModelScope.launch {
            repository.deleteBudgetEstimateById(id)
        }
    }

    fun clearAllBudgetEstimates() {
        viewModelScope.launch {
            repository.clearAllBudgetEstimates()
        }
    }

    fun addSampleTransactions() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val dayMillis = 24 * 60 * 60 * 1000L
            
            val samples = listOf(
                ExpenseEntity(title = "Salary Credited", amount = 45000.0, type = "CREDIT", category = "Salary", dateMillis = now - 5 * dayMillis, notes = "Monthly salary"),
                ExpenseEntity(title = "Grocery Shopping", amount = 1250.0, type = "DEBIT", category = "Food", dateMillis = now - 4 * dayMillis, notes = "Supermarket restock"),
                ExpenseEntity(title = "Petrol Fillup", amount = 800.0, type = "DEBIT", category = "Transport", dateMillis = now - 3 * dayMillis, notes = "Regular fuel"),
                ExpenseEntity(title = "Electricity Bill", amount = 2100.0, type = "DEBIT", category = "Utilities", dateMillis = now - 2 * dayMillis, notes = "Power grid"),
                ExpenseEntity(title = "Movie Night", amount = 650.0, type = "DEBIT", category = "Entertainment", dateMillis = now - 1 * dayMillis, notes = "Popcorn and ticket"),
                ExpenseEntity(title = "Freelance UI Project", amount = 12000.0, type = "CREDIT", category = "Business", dateMillis = now, notes = "Logo complete"),
                ExpenseEntity(title = "Dinner Order", amount = 450.0, type = "DEBIT", category = "Food", dateMillis = now, notes = "Ordered online food")
            )
            for (sample in samples) {
                repository.insert(sample)
            }

            // Also add some budget estimates for prototyping!
            val budgetSamples = listOf(
                com.example.data.BudgetEstimateEntity(
                    title = "Agla Mahine ka Rent",
                    estimatedAmount = 8500.0,
                    category = "Utilities",
                    notes = "Landlord payment on 1st",
                    plannedDateMillis = now + 15 * dayMillis
                ),
                com.example.data.BudgetEstimateEntity(
                    title = "Naya Smartwatch buy",
                    estimatedAmount = 3500.0,
                    category = "Shopping",
                    notes = "Birthday gift estimate",
                    plannedDateMillis = now + 20 * dayMillis
                )
            )
            for (bSample in budgetSamples) {
                repository.insertBudgetEstimate(bSample)
            }
        }
    }

    fun clearAllTransactions() {
        viewModelScope.launch {
            repository.clearAll()
            repository.clearAllBudgetEstimates()
        }
    }
}

class ExpenseViewModelFactory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ExpenseViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ExpenseViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
