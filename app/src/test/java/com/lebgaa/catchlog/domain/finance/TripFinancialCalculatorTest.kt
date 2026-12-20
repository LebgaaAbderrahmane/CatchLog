package com.lebgaa.catchlog.domain.finance

import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TripFinancialCalculatorTest {
    private fun catch(
        id: String,
        weightGrams: Long,
        deletedAt: Long? = null,
    ) = CatchEntry(
        id = id,
        businessId = "business-1",
        tripId = "trip-1",
        species = "Sardine",
        weightGrams = weightGrams,
        qualityGrade = null,
        notes = null,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun expense(
        id: String,
        amountMinor: Long,
        deletedAt: Long? = null,
    ) = Expense(
        id = id,
        businessId = "business-1",
        tripId = "trip-1",
        category = ExpenseCategory.FUEL,
        amountMinor = amountMinor,
        note = null,
        incurredAt = 1L,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun sale(
        id: String,
        totalAmountMinor: Long,
        deletedAt: Long? = null,
    ) = Sale(
        id = id,
        businessId = "business-1",
        tripId = "trip-1",
        species = "Sardine",
        weightGrams = 1_000L,
        buyerName = null,
        totalAmountMinor = totalAmountMinor,
        soldAt = 1L,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    @Test
    fun zeroEntriesReturnsExplicitZeroSummaryWithCurrency() {
        val summary = TripFinancialCalculator.fromEntries(
            tripId = "trip-1",
            currencyCode = "DZD",
            entries = TripEntries(),
        )
        assertEquals("trip-1", summary.tripId)
        assertEquals("DZD", summary.currencyCode)
        assertEquals(0L, summary.totalRevenueMinor)
        assertEquals(0L, summary.totalOperatingCostMinor)
        assertEquals(0L, summary.estimatedResultMinor)
        assertEquals(0, summary.catchCount)
        assertEquals(0, summary.expenseCount)
        assertEquals(0, summary.saleCount)
        assertEquals(0L, summary.totalCatchWeightGrams)
    }

    @Test
    fun mixedEntriesSumExactValuesAndExcludeTombstones() {
        val summary = TripFinancialCalculator.fromEntries(
            tripId = "trip-1",
            currencyCode = "DZD",
            entries = TripEntries(
                catches = listOf(
                    catch("c1", 1_000L),
                    catch("c2", 2_500L),
                    catch("c3", 9_999L, deletedAt = 50L),
                ),
                expenses = listOf(
                    expense("e1", 1_000L),
                    expense("e2", 750L),
                    expense("e3", 9_999L, deletedAt = 50L),
                ),
                sales = listOf(
                    sale("s1", 5_000L),
                    sale("s2", 3_000L),
                    sale("s3", 9_000L, deletedAt = 50L),
                ),
            ),
        )
        assertEquals(8_000L, summary.totalRevenueMinor)
        assertEquals(1_750L, summary.totalOperatingCostMinor)
        assertEquals(6_250L, summary.estimatedResultMinor)
        assertEquals(2, summary.catchCount)
        assertEquals(2, summary.expenseCount)
        assertEquals(2, summary.saleCount)
        assertEquals(3_500L, summary.totalCatchWeightGrams)
    }

    @Test
    fun expensesOnlyIsNegativeAndSalesOnlyIsPositive() {
        val expensesOnly = TripFinancialCalculator.fromEntries(
            tripId = "trip-1",
            currencyCode = "DZD",
            entries = TripEntries(
                expenses = listOf(expense("e1", 1_000L), expense("e2", 500L)),
            ),
        )
        assertEquals(0L, expensesOnly.totalRevenueMinor)
        assertEquals(1_500L, expensesOnly.totalOperatingCostMinor)
        assertEquals(-1_500L, expensesOnly.estimatedResultMinor)

        val salesOnly = TripFinancialCalculator.fromEntries(
            tripId = "trip-1",
            currencyCode = "DZD",
            entries = TripEntries(
                sales = listOf(sale("s1", 5_000L)),
            ),
        )
        assertEquals(5_000L, salesOnly.totalRevenueMinor)
        assertEquals(0L, salesOnly.totalOperatingCostMinor)
        assertEquals(5_000L, salesOnly.estimatedResultMinor)
    }

    @Test
    fun fromAggregatesUsesExactCountsAndSubtractsCostsFromRevenue() {
        val summary = TripFinancialCalculator.fromAggregates(
            tripId = "trip-1",
            currencyCode = "EUR",
            aggregates = TripFinancialAggregates(
                catchCount = 3,
                totalCatchWeightGrams = 4_000L,
                expenseCount = 2,
                totalOperatingCostMinor = 10_000L,
                saleCount = 1,
                totalRevenueMinor = 15_000L,
            ),
        )
        assertEquals("EUR", summary.currencyCode)
        assertEquals(5_000L, summary.estimatedResultMinor)
        assertEquals(3, summary.catchCount)
        assertEquals(2, summary.expenseCount)
        assertEquals(1, summary.saleCount)
        assertEquals(4_000L, summary.totalCatchWeightGrams)
    }

    @Test
    fun overflowFailsWithClearArithmeticErrors() {
        val revenueOverflow = assertThrows(ArithmeticException::class.java) {
            TripFinancialCalculator.fromEntries(
                tripId = "trip-1",
                currencyCode = "DZD",
                entries = TripEntries(
                    sales = listOf(
                        sale("s1", Long.MAX_VALUE),
                        sale("s2", 1L),
                    ),
                ),
            )
        }
        assertEquals("Total revenue overflow", revenueOverflow.message)

        val costOverflow = assertThrows(ArithmeticException::class.java) {
            TripFinancialCalculator.fromEntries(
                tripId = "trip-1",
                currencyCode = "DZD",
                entries = TripEntries(
                    expenses = listOf(
                        expense("e1", Long.MAX_VALUE),
                        expense("e2", 1L),
                    ),
                ),
            )
        }
        assertEquals("Total operating cost overflow", costOverflow.message)

        val weightOverflow = assertThrows(ArithmeticException::class.java) {
            TripFinancialCalculator.fromEntries(
                tripId = "trip-1",
                currencyCode = "DZD",
                entries = TripEntries(
                    catches = listOf(
                        catch("c1", Long.MAX_VALUE),
                        catch("c2", 1L),
                    ),
                ),
            )
        }
        assertEquals("Total catch weight overflow", weightOverflow.message)
    }
}
