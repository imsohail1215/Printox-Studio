package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "budget_estimates")
data class BudgetEstimateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val estimatedAmount: Double,
    val category: String,
    val notes: String = "",
    val plannedDateMillis: Long,
    val isConverted: Boolean = false
)
