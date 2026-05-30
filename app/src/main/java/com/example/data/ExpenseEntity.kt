package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val amount: Double,
    val type: String, // "CREDIT" or "DEBIT"
    val category: String,
    val dateMillis: Long,
    val notes: String = ""
)
