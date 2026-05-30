package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModelProvider
import com.example.data.ExpenseDatabase
import com.example.data.ExpenseEntity
import com.example.data.ExpenseRepository
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

val defaultDebitCategories = listOf("Food", "Transport", "Utilities", "Shopping", "Entertainment", "Health", "Others")
val defaultCreditCategories = listOf("Salary", "Business", "Investment", "Pocket Money", "Others")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Setup Room Database & Repository
        val database = ExpenseDatabase.getDatabase(this)
        val repository = ExpenseRepository(database.expenseDao)
        val factory = ExpenseViewModelFactory(repository)
        val viewModel = ViewModelProvider(this, factory)[ExpenseViewModel::class.java]

        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    ExpenseTrackerScreen(
                        viewModel = viewModel,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseTrackerScreen(
    viewModel: ExpenseViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val budgetEstimates by viewModel.budgetEstimates.collectAsState()
    val customCategories by viewModel.customCategories.collectAsState()
    
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddBudgetDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var categoryTypeContext by remember { mutableStateOf("DEBIT") } // "DEBIT" or "CREDIT"
    var showSampleCnfDialog by remember { mutableStateOf(false) }
    
    // 0 = Reports, 1 = Transactions, 2 = Budget Estimates (Future report & planning)
    var activeTab by remember { mutableStateOf(0) }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header with simple actions
            HeaderSection(
                onResetClick = { viewModel.clearAllTransactions() },
                onAddSampleClick = { showSampleCnfDialog = true }
            )

            // Main Wallet Summary Canvas
            WalletCardSection(
                summary = uiState.summary
            )

            // Quick Stats Grid
            StatsRowSection(
                summary = uiState.summary
            )

            // Dynamic Timeframe Selector
            TimeframeSelector(
                selectedTimeframe = uiState.selectedTimeframe,
                onTimeframeSelected = { viewModel.changeTimeframe(it) }
            )

            // Search Bar
            SearchBarSection(
                searchQuery = uiState.searchQuery,
                onQueryChanged = { viewModel.changeSearchQuery(it) }
            )

            // Navigation tabs - 3-Tab dynamic minimalist view
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("Reports", "Transactions", "Budget Plan").forEachIndexed { index, title ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (activeTab == index) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            )
                            .clickable { activeTab = index }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = if (activeTab == index) MaterialTheme.colorScheme.onPrimary 
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Tabs Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    0 -> {
                        ReportsTabContent(
                            uiState = uiState,
                            onAddSampleClick = { viewModel.addSampleTransactions() }
                        )
                    }
                    1 -> {
                        TransactionsTabContent(
                            uiState = uiState,
                            onDeleteClick = { viewModel.deleteTransaction(it) },
                            onAddFirstClick = { showAddDialog = true }
                        )
                    }
                    2 -> {
                        BudgetTabContent(
                            budgetEstimates = budgetEstimates,
                            onConvertClick = { estimate ->
                                viewModel.convertBudgetToExpense(estimate)
                            },
                            onDeleteClick = { estimateId ->
                                viewModel.deleteBudgetEstimate(estimateId)
                            },
                            onAddBudgetClick = { showAddBudgetDialog = true }
                        )
                    }
                }
            }
        }

        // Floating Action Button with double options (or single dynamic depending on Active Tab!)
        ExtendedFloatingActionButton(
            onClick = {
                if (activeTab == 2) {
                    showAddBudgetDialog = true
                } else {
                    showAddDialog = true
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = { 
                Icon(
                    imageVector = if (activeTab == 2) Icons.Rounded.CalendarToday else Icons.Rounded.Add,
                    contentDescription = "Action Button"
                )
            },
            text = { 
                Text(
                    text = if (activeTab == 2) "Naya Budget Estimate" else "Naya Ek Kharch / Income",
                    fontWeight = FontWeight.Bold
                )
            }
        )

        // Custom Floating Dialog for Adding New Transaction
        if (showAddDialog) {
            val allCustomDebits = customCategories.filter { it.type == "DEBIT" }.map { it.name }
            val allCustomCredits = customCategories.filter { it.type == "CREDIT" }.map { it.name }
            
            AddTransactionDialog(
                onDismiss = { showAddDialog = false },
                customDebits = allCustomDebits,
                customCredits = allCustomCredits,
                onAddCategoryClick = { type ->
                    categoryTypeContext = type
                    showAddCategoryDialog = true
                },
                onSave = { title, amount, type, category, dateMillis, notes ->
                    viewModel.addTransaction(title, amount, type, category, dateMillis, notes)
                    showAddDialog = false
                }
            )
        }

        // Custom Floating Dialog for Dynamic Custom Category addition
        if (showAddCategoryDialog) {
            AddCategoryDialog(
                onDismiss = { showAddCategoryDialog = false },
                defaultType = categoryTypeContext,
                onSave = { name, type ->
                    viewModel.addCategory(name, type)
                    showAddCategoryDialog = false
                }
            )
        }

        // Custom Floating Dialog for Future Budget Estimation planning
        if (showAddBudgetDialog) {
            val allCustomDebits = customCategories.filter { it.type == "DEBIT" }.map { it.name }
            val combinedDebits = (defaultDebitCategories + allCustomDebits).distinct()
            
            AddBudgetEstimateDialog(
                onDismiss = { showAddBudgetDialog = false },
                categories = combinedDebits,
                onAddCategoryClick = {
                    categoryTypeContext = "DEBIT"
                    showAddCategoryDialog = true
                },
                onSave = { title, estimateAmt, category, notes, plannedDate ->
                    viewModel.addBudgetEstimate(title, estimateAmt, category, notes, plannedDate)
                    showAddBudgetDialog = false
                }
            )
        }

        // Sample data dialog verification
        if (showSampleCnfDialog) {
            AlertDialog(
                onDismissRequest = { showSampleCnfDialog = false },
                title = { Text("Load Sample & Budget Data?") },
                text = { Text("Yeh app me stats, dynamic reports, aur budgets check karne ke liye live samples automatically load karega. Kya aap chahte hain?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.addSampleTransactions()
                            showSampleCnfDialog = false
                        }
                    ) {
                        Text("Load", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSampleCnfDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun HeaderSection(
    onResetClick: () -> Unit,
    onAddSampleClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "My Expenses",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Text(
                text = "Track Karo",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = onAddSampleClick,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = "Load Sample Data",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onResetClick,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Reset Database",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun WalletCardSection(
    summary: TransactionSummary
) {
    val formattedBalance = formatCurrency(summary.totalBalance)
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary
                        )
                    )
                )
                .padding(24.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TOTAL BALANCE",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Icon(
                        Icons.Rounded.Savings,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (summary.totalBalance >= 0) "₹$formattedBalance" else "-₹${formatCurrency(Math.abs(summary.totalBalance))}",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Income",
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "CREDIT (EARNED)",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "₹${formatCurrency(summary.totalCredit)}",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = "Spent",
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "DEBIT (SPENT)",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "₹${formatCurrency(summary.totalDebit)}",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsRowSection(summary: TransactionSummary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Saving Stat Card
        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "TOTAL SAVINGS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "₹${formatCurrency(summary.totalSavings)}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Avg Expense Stat Card
        Card(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "DAILY AVERAGE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "₹${formatCurrency(summary.avgDailyExpense)}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
fun TimeframeSelector(
    selectedTimeframe: Timeframe,
    onTimeframeSelected: (Timeframe) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Timeframe.values().forEach { timeframe ->
            val isSelected = selectedTimeframe == timeframe
            val label = when (timeframe) {
                Timeframe.ALL -> "Sabhi (All)"
                Timeframe.TODAY -> "Aaj (Today)"
                Timeframe.THIS_WEEK -> "Hafta (Week)"
                Timeframe.THIS_MONTH -> "Mahina (Month)"
            }

            FilterChip(
                selected = isSelected,
                onClick = { onTimeframeSelected(timeframe) },
                label = { Text(label, fontWeight = FontWeight.Bold) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            )
        }
    }
}

@Composable
fun SearchBarSection(
    searchQuery: String,
    onQueryChanged: (String) -> Unit
) {
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onQueryChanged,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        placeholder = { Text("Search transactions (i.e. Food, Salary)...") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onQueryChanged("") }) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                }
            }
        },
        shape = RoundedCornerShape(14.dp),
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
fun ReportsTabContent(
    uiState: ExpenseUiState,
    onAddSampleClick: () -> Unit
) {
    if (uiState.transactions.isEmpty()) {
        EmptyTransactionsState(onAddSampleClick)
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            // 7 Days Bar Chart Card
            item {
                WeeklyTrendChartCard(weeklyReport = uiState.weeklyReport)
            }

            // Categories list summary
            item {
                Text(
                    text = "Category Analytics (Kharch)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 20.dp, bottom = 10.dp)
                )
            }

            if (uiState.categorySummaries.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = "Koi Debit/Kharch transactions nahi hain.",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(uiState.categorySummaries) { catSum ->
                    CategoryProgressItem(catSum)
                }
            }
        }
    }
}

@Composable
fun TransactionsTabContent(
    uiState: ExpenseUiState,
    onDeleteClick: (ExpenseEntity) -> Unit,
    onAddFirstClick: () -> Unit
) {
    if (uiState.transactions.isEmpty()) {
        EmptyTransactionsState(onAddFirstClick)
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(uiState.datedGroups) { group ->
                Column {
                    // Date Header Panel
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = group.dateLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (group.totalCreditOfDay > 0) {
                                Text(
                                    text = "+₹${formatCurrency(group.totalCreditOfDay)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF4CAF50)
                                )
                            }
                            if (group.totalDebitOfDay > 0) {
                                Text(
                                    text = "-₹${formatCurrency(group.totalDebitOfDay)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFF5252)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Group Items
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.expenses.forEach { expense ->
                            TransactionListItem(
                                expense = expense,
                                onDelete = { onDeleteClick(expense) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyTrendChartCard(
    weeklyReport: List<WeeklyReportBar>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Weekly automated Report",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Last 7 Days (Spent)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black
                    )
                }
                Icon(
                    Icons.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Bars canvas representation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                weeklyReport.forEach { bar ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            // Rounded bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(bar.percentage.coerceIn(0.04f, 1.0f))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.tertiary,
                                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                                            )
                                        )
                                    )
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = bar.dayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (bar.amount > 0) "₹${formatCompact(bar.amount)}" else "0",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryProgressItem(
    catSum: CategorySummary
) {
    val categoryIcon = getCategoryIcon(catSum.category)
    val percentageLabel = String.format("%.1f%%", catSum.percentage * 100f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = catSum.category,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "₹${formatCurrency(catSum.amount)} ($percentageLabel)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { catSum.percentage },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
fun TransactionListItem(
    expense: ExpenseEntity,
    onDelete: () -> Unit
) {
    val isDebit = expense.type == "DEBIT"
    val categoryIcon = getCategoryIcon(expense.category)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (isDebit) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        else Color(0xFFE8F5E9)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = expense.category,
                    tint = if (isDebit) MaterialTheme.colorScheme.error else Color(0xFF2E7D32),
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = expense.category,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (expense.notes.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                        )
                        Text(
                            text = expense.notes,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = if (isDebit) "-₹${formatCurrency(expense.amount)}" else "+₹${formatCurrency(expense.amount)}",
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = if (isDebit) Color(0xFFFF5252) else Color(0xFF4CAF50),
                modifier = Modifier.padding(horizontal = 6.dp)
            )

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyTransactionsState(
    onTriggerClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Category,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Koi transactions nahi hain",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Dashboard empty hai! Naya Transaction click karke add karein ya niche button se dummy data lagayein.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onTriggerClick) {
                Text("Add Sample Transactions", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==========================================
// NEW: BUDGET & ESTIMATION FEATURE COMPONENTS
// ==========================================

@Composable
fun BudgetTabContent(
    budgetEstimates: List<com.example.data.BudgetEstimateEntity>,
    onConvertClick: (com.example.data.BudgetEstimateEntity) -> Unit,
    onDeleteClick: (Long) -> Unit,
    onAddBudgetClick: () -> Unit
) {
    if (budgetEstimates.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Koi Budget Estimates nahi hain",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Aapne aane wale kharcho ya major goals ke liye koi budget estimate nahi banaya hai. Naya Plan add karein!",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = onAddBudgetClick) {
                    Text("Naya Estimate Add Karein", fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        val totalEstimated = budgetEstimates.filter { !it.isConverted }.sumOf { it.estimatedAmount }
        val totalConverted = budgetEstimates.filter { it.isConverted }.sumOf { it.estimatedAmount }
        
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 88.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Budget Projections Analytics Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "BUDGET ESTIMATION",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Icon(
                                Icons.Rounded.QueryStats,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "₹${formatCurrency(totalEstimated)}",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Estimated (Pending Kharch)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "₹${formatCurrency(totalConverted)}",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Converted to Expenses",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My Future Budget Projections",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black
                    )
                    TextButton(onClick = onAddBudgetClick) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Estimate", fontWeight = FontWeight.Bold)
                    }
                }
            }

            items(budgetEstimates) { estimate ->
                BudgetEstimateCard(
                    estimate = estimate,
                    onConvertClick = { onConvertClick(estimate) },
                    onDeleteClick = { onDeleteClick(estimate.id) }
                )
            }
        }
    }
}

@Composable
fun BudgetEstimateCard(
    estimate: com.example.data.BudgetEstimateEntity,
    onConvertClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val categoryIcon = getCategoryIcon(estimate.category)
    val plannedDateStr = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(estimate.plannedDateMillis))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (estimate.isConverted) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                             else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (estimate.isConverted) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = null,
                        tint = if (estimate.isConverted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                               else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = estimate.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (estimate.isConverted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                               else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = estimate.category,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (estimate.isConverted) 0.5f else 1f),
                            fontWeight = FontWeight.SemiBold
                        )
                        Box(modifier = Modifier.size(3.dp).clip(CircleShape).background(Color.Gray.copy(alpha = 0.5f)))
                        Text(
                            text = "Proj. Date: $plannedDateStr",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (estimate.isConverted) 0.5f else 0.8f)
                        )
                    }
                }

                Text(
                    text = "₹${formatCurrency(estimate.estimatedAmount)}",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = if (estimate.isConverted) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                           else MaterialTheme.colorScheme.tertiary
                )
            }

            if (estimate.notes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = estimate.notes,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (estimate.isConverted) 0.4f else 0.8f),
                    modifier = Modifier.padding(start = 52.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    if (estimate.isConverted) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Log Book Me Added",
                            fontSize = 11.sp,
                            color = Color(0xFF4CAF50),
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Pending Projection",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = "Delete estimate",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (!estimate.isConverted) {
                        Button(
                            onClick = onConvertClick,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Done,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Convert of Expense", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddBudgetEstimateDialog(
    onDismiss: () -> Unit,
    categories: List<String>,
    onAddCategoryClick: () -> Unit,
    onSave: (String, Double, String, String, Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var estimatedAmountStr by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(categories.firstOrNull() ?: "Food") }
    var notes by remember { mutableStateOf("") }
    var daysPlannedInFuture by remember { mutableStateOf("7") }

    LaunchedEffect(categories) {
        if (!categories.contains(selectedCategory)) {
            selectedCategory = categories.firstOrNull() ?: "Food"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            LazyColumn(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Text(
                        text = "Aane Wala Budget Estimate",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black
                    )
                }

                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Estimate Title") },
                        placeholder = { Text("e.g. Electricity bill, Rent share") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }

                item {
                    OutlinedTextField(
                        value = estimatedAmountStr,
                        onValueChange = { estimatedAmountStr = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Estimated Amount (₹)") },
                        placeholder = { Text("0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Select Category",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        TextButton(onClick = onAddCategoryClick) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Category", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = getCategoryIcon(cat),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = daysPlannedInFuture,
                        onValueChange = { daysPlannedInFuture = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Kitne din baad ka projection hai?") },
                        placeholder = { Text("7") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }

                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Notes / Assumptions (Optional)") },
                        placeholder = { Text("Enter detail to calculate or track better...") },
                        shape = RoundedCornerShape(12.dp),
                        maxLines = 3
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Radd")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val amtNum = estimatedAmountStr.toDoubleOrNull() ?: 0.0
                                val days = daysPlannedInFuture.toLongOrNull() ?: 7L
                                val plannedMillis = System.currentTimeMillis() + (days * 24 * 60 * 60 * 1000L)
                                if (title.isNotBlank() && amtNum > 0.0) {
                                    onSave(
                                        title,
                                        amtNum,
                                        selectedCategory,
                                        notes,
                                        plannedMillis
                                    )
                                }
                            },
                            enabled = title.isNotBlank() && (estimatedAmountStr.toDoubleOrNull() ?: 0.0) > 0.0,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Surakshit Done", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddTransactionDialog(
    onDismiss: () -> Unit,
    customDebits: List<String>,
    customCredits: List<String>,
    onAddCategoryClick: (String) -> Unit,
    onSave: (String, Double, String, String, Long, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("DEBIT") } // "DEBIT" or "CREDIT"
    var selectedCategory by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val activeCats = if (type == "DEBIT") {
        (defaultDebitCategories + customDebits).distinct()
    } else {
        (defaultCreditCategories + customCredits).distinct()
    }

    LaunchedEffect(type, activeCats) {
        selectedCategory = activeCats.firstOrNull() ?: "Others"
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            LazyColumn(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Text(
                        text = "Naya Transaction",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black
                    )
                }

                // Credit vs Debit toggle buttons
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("DEBIT" to "Debit (Spent)", "CREDIT" to "Credit (Earned)").forEach { (tCode, label) ->
                            val active = type == tCode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (active) {
                                            if (tCode == "DEBIT") MaterialTheme.colorScheme.error
                                            else Color(0xFF2E7D32)
                                        } else Color.Transparent
                                    )
                                    .clickable { type = tCode }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                // Title Input
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Transaction Title") },
                        placeholder = { Text("e.g. Shopping checkout, chai, rent") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }

                // Amount Input
                item {
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Amount (₹)") },
                        placeholder = { Text("0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )
                }

                // Category chips selector with options
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Select Category",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        TextButton(onClick = { onAddCategoryClick(type) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Category", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeCats.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 12.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = getCategoryIcon(cat),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                // Short Note Input
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Notes (Optional)") },
                        placeholder = { Text("Add more detail...") },
                        shape = RoundedCornerShape(12.dp),
                        maxLines = 2
                    )
                }

                // CTA Action Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Radd Karein")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val amtNum = amountStr.toDoubleOrNull() ?: 0.0
                                if (title.isNotBlank() && amtNum > 0.0) {
                                    onSave(
                                        title,
                                        amtNum,
                                        type,
                                        selectedCategory,
                                        System.currentTimeMillis(),
                                        notes
                                    )
                                }
                            },
                            enabled = title.isNotBlank() && (amountStr.toDoubleOrNull() ?: 0.0) > 0.0,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Surakshit (Save)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddCategoryDialog(
    onDismiss: () -> Unit,
    defaultType: String,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(defaultType) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Nayi Category Add Karein",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Category Name") },
                    placeholder = { Text("e.g. Subscriptions, Fuel, Rent") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("DEBIT" to "Debit (Kharch)", "CREDIT" to "Credit (Aamdani)").forEach { (tCode, label) ->
                        val active = type == tCode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (active) {
                                        if (tCode == "DEBIT") MaterialTheme.colorScheme.error
                                        else Color(0xFF2E7D32)
                                    } else Color.Transparent
                                )
                                .clickable { type = tCode }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Radd")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onSave(name.trim(), type)
                            }
                        },
                        enabled = name.isNotBlank(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Category", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Global Help Functions
fun formatCurrency(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
    return formatter.format(amount)
}

fun formatCompact(amount: Double): String {
    return when {
        amount >= 10000000 -> String.format("%.1fCr", amount / 10000000.0)
        amount >= 100000 -> String.format("%.1fL", amount / 100000.0)
        amount >= 1000 -> String.format("%.1fK", amount / 1000.0)
        else -> String.format("%.0f", amount)
    }
}

fun getCategoryIcon(catName: String): ImageVector {
    return when (catName.lowercase()) {
        "food" -> Icons.Rounded.Restaurant
        "transport" -> Icons.Rounded.DirectionsCar
        "utilities" -> Icons.Rounded.Bolt
        "shopping" -> Icons.Rounded.ShoppingCart
        "entertainment" -> Icons.Rounded.Movie
        "health" -> Icons.Rounded.LocalHospital
        "salary" -> Icons.Rounded.MonetizationOn
        "business" -> Icons.Rounded.Business
        "investment" -> Icons.Rounded.TrendingUp
        "pocket money" -> Icons.Rounded.Savings
        else -> Icons.Rounded.Category
    }
}
