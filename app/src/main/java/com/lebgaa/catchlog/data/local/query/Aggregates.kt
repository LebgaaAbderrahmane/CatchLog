package com.lebgaa.catchlog.data.local.query

import androidx.room.ColumnInfo

data class CatchAggregate(
    @ColumnInfo(name = "catch_count")
    val catchCount: Int,
    @ColumnInfo(name = "total_weight_grams")
    val totalWeightGrams: Long,
)

data class ExpenseAggregate(
    @ColumnInfo(name = "expense_count")
    val expenseCount: Int,
    @ColumnInfo(name = "total_amount_minor")
    val totalAmountMinor: Long,
)

data class SaleAggregate(
    @ColumnInfo(name = "sale_count")
    val saleCount: Int,
    @ColumnInfo(name = "total_amount_minor")
    val totalAmountMinor: Long,
)
