package com.lebgaa.catchlog.domain.finance

import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.TripFinancialSummary

/**
 * Pre-aggregated entry values for one trip. The data layer obtains these with
 * separate SQL aggregates, never by joining catch/expense/sale rows together.
 */
data class TripFinancialAggregates(
    val catchCount: Int = 0,
    val totalCatchWeightGrams: Long = 0L,
    val expenseCount: Int = 0,
    val totalOperatingCostMinor: Long = 0L,
    val saleCount: Int = 0,
    val totalRevenueMinor: Long = 0L,
)

object TripFinancialCalculator {
    fun fromEntries(
        tripId: String,
        currencyCode: String,
        entries: TripEntries,
    ): TripFinancialSummary {
        val activeCatches = entries.catches.filter { it.deletedAt == null }
        val activeExpenses = entries.expenses.filter { it.deletedAt == null }
        val activeSales = entries.sales.filter { it.deletedAt == null }

        val totalCatchWeightGrams = activeCatches.fold(0L) { total, entry ->
            addExact(total, entry.weightGrams, "Total catch weight")
        }
        val totalOperatingCostMinor = activeExpenses.fold(0L) { total, entry ->
            addExact(total, entry.amountMinor, "Total operating cost")
        }
        val totalRevenueMinor = activeSales.fold(0L) { total, entry ->
            addExact(total, entry.totalAmountMinor, "Total revenue")
        }

        return fromAggregates(
            tripId = tripId,
            currencyCode = currencyCode,
            aggregates = TripFinancialAggregates(
                catchCount = activeCatches.size,
                totalCatchWeightGrams = totalCatchWeightGrams,
                expenseCount = activeExpenses.size,
                totalOperatingCostMinor = totalOperatingCostMinor,
                saleCount = activeSales.size,
                totalRevenueMinor = totalRevenueMinor,
            ),
        )
    }

    fun fromAggregates(
        tripId: String,
        currencyCode: String,
        aggregates: TripFinancialAggregates,
    ): TripFinancialSummary {
        val estimatedResultMinor = subtractExact(
            aggregates.totalRevenueMinor,
            aggregates.totalOperatingCostMinor,
            "Estimated result",
        )
        return TripFinancialSummary(
            tripId = tripId,
            currencyCode = currencyCode,
            totalRevenueMinor = aggregates.totalRevenueMinor,
            totalOperatingCostMinor = aggregates.totalOperatingCostMinor,
            estimatedResultMinor = estimatedResultMinor,
            catchCount = aggregates.catchCount,
            expenseCount = aggregates.expenseCount,
            saleCount = aggregates.saleCount,
            totalCatchWeightGrams = aggregates.totalCatchWeightGrams,
        )
    }

    private fun addExact(left: Long, right: Long, label: String): Long =
        try {
            Math.addExact(left, right)
        } catch (_: ArithmeticException) {
            throw ArithmeticException("$label overflow")
        }

    private fun subtractExact(left: Long, right: Long, label: String): Long =
        try {
            Math.subtractExact(left, right)
        } catch (_: ArithmeticException) {
            throw ArithmeticException("$label overflow")
        }
}
