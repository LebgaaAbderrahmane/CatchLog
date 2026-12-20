package com.lebgaa.catchlog.report

import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripReportSnapshot
import com.lebgaa.catchlog.domain.model.TripStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.Instant

class TripCsvExporterTest {

    private fun millis(value: String): Long = Instant.parse(value).toEpochMilli()

    private val trip = Trip(
        id = "trip-1",
        businessId = "biz-1",
        tripReference = "TR-20261220-ABC123",
        vesselId = "vessel-1",
        captainId = "captain-1",
        captainNameSnapshot = "Captain, \"One\"",
        status = TripStatus.SUBMITTED,
        departureAt = millis("2026-12-20T08:00:00Z"),
        returnAt = millis("2026-12-20T16:00:00Z"),
        generalArea = "North\nBank",
        notes = "Trip = safe? @home",
        submittedAt = millis("2026-12-20T17:00:00Z"),
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun catchEntry(
        id: String = "catch-1",
        createdAt: Long = 10L,
    ) = CatchEntry(
        id = id,
        businessId = "biz-1",
        tripId = "trip-1",
        species = "Sardine",
        weightGrams = 1500L,
        qualityGrade = "A",
        notes = "Fresh, iced",
        createdAt = createdAt,
        localUpdatedAt = createdAt,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private val expense = Expense(
        id = "expense-1",
        businessId = "biz-1",
        tripId = "trip-1",
        category = ExpenseCategory.FUEL,
        amountMinor = 4550L,
        note = "=SUM(A1:A2)",
        incurredAt = millis("2026-12-20T09:00:00Z"),
        createdAt = 20L,
        localUpdatedAt = 20L,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private val sale = Sale(
        id = "sale-1",
        businessId = "biz-1",
        tripId = "trip-1",
        species = "Sardine",
        weightGrams = 1000L,
        buyerName = "+Buyer, Inc.",
        totalAmountMinor = 10050L,
        soldAt = millis("2026-12-20T15:00:00Z"),
        createdAt = 30L,
        localUpdatedAt = 30L,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun snapshot(
        catches: List<CatchEntry> = listOf(catchEntry()),
        expenses: List<Expense> = listOf(expense),
        sales: List<Sale> = listOf(sale),
    ) = TripReportSnapshot(
        trip = trip,
        vesselName = "Amira, \"Blue\"",
        entries = TripEntries(catches = catches, expenses = expenses, sales = sales),
        summary = TripFinancialSummary(
            tripId = "trip-1",
            currencyCode = "DZD",
            totalRevenueMinor = sales.sumOf { it.totalAmountMinor },
            totalOperatingCostMinor = expenses.sumOf { it.amountMinor },
            estimatedResultMinor = sales.sumOf { it.totalAmountMinor } - expenses.sumOf { it.amountMinor },
            catchCount = catches.size,
            expenseCount = expenses.size,
            saleCount = sales.size,
            totalCatchWeightGrams = catches.sumOf { it.weightGrams },
        ),
    )

    private fun parseCsv(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < csv.length && csv[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row += cell.toString()
                        cell.setLength(0)
                    }

                    '\r' -> {
                        if (i + 1 < csv.length && csv[i + 1] == '\n') i++
                        row += cell.toString()
                        cell.setLength(0)
                        rows += row
                        row = mutableListOf()
                    }

                    '\n' -> {
                        row += cell.toString()
                        cell.setLength(0)
                        rows += row
                        row = mutableListOf()
                    }

                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row += cell.toString()
            rows += row
        }
        return rows
    }

    @Test
    fun goldenCsvIsDeterministicEscapedAndRoundTrips() {
        val snap = snapshot()
        val csv = TripCsvExporter.export(snap)
        assertEquals(csv, TripCsvExporter.export(snap))
        assertTrue(csv.endsWith("\r\n"))
        assertFalse(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\r\n"))
        assertTrue(csv.contains("\"Captain, \"\"One\"\"\""))
        assertTrue(csv.contains("\"North\nBank\""))
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("'+Buyer, Inc."))

        val rows = parseCsv(csv)
        val header = rows.first()
        assertEquals(37, header.size)
        val data = rows.drop(1)
        assertEquals(listOf("TRIP", "CATCH", "EXPENSE", "SALE", "EXPENSE_TOTAL", "SALE_TOTAL", "SUMMARY"), data.map { it[0] })
        val byType = data.associateBy { it[0] }
        assertEquals("North\nBank", byType["TRIP"]!![header.indexOf("general_area")])
        assertEquals("Amira, \"Blue\"", byType["TRIP"]!![header.indexOf("vessel_name")])
        assertEquals("Sardine", byType["CATCH"]!![header.indexOf("species")])
        assertEquals("1500", byType["CATCH"]!![header.indexOf("weight_grams")])
        assertEquals("1.5 kg", byType["CATCH"]!![header.indexOf("weight_kg")])
        assertEquals("45.50 DZD", byType["EXPENSE"]!![header.indexOf("amount")])
        assertEquals("'=SUM(A1:A2)", byType["EXPENSE"]!![header.indexOf("notes")])
        assertEquals("'+Buyer, Inc.", byType["SALE"]!![header.indexOf("buyer_name")])
        assertEquals("100.50 DZD", byType["SALE"]!![header.indexOf("amount")])
        assertEquals("100.50 DZD", byType["SALE_TOTAL"]!![header.indexOf("amount")])
        assertEquals("45.50 DZD", byType["EXPENSE_TOTAL"]!![header.indexOf("amount")])
        assertEquals("55.00 DZD", byType["SUMMARY"]!![header.indexOf("estimated_result")])
        assertEquals("1", byType["SUMMARY"]!![header.indexOf("catch_count")])
    }

    @Test
    fun emptyTripAndNegativeResultAndUnicodeRoundTrip() {
        val unicodeCatch = catchEntry(id = "catch-u", createdAt = 5L).copy(
            species = "Thon rouge 🐟",
            weightGrams = 12345L,
            notes = "Line1\r\nLine2, \"quoted\"",
        )
        val snap = snapshot(catches = listOf(unicodeCatch), expenses = listOf(expense), sales = emptyList()).copy(
            summary = TripFinancialSummary(
                tripId = "trip-1",
                currencyCode = "DZD",
                totalRevenueMinor = 0L,
                totalOperatingCostMinor = 4550L,
                estimatedResultMinor = -4550L,
                catchCount = 1,
                expenseCount = 1,
                saleCount = 0,
                totalCatchWeightGrams = 12345L,
            ),
        )
        val rows = parseCsv(TripCsvExporter.export(snap))
        val header = rows.first()
        val catchRow = rows.first { it[0] == "CATCH" }
        assertEquals("Thon rouge 🐟", catchRow[header.indexOf("species")])
        assertEquals("Line1\r\nLine2, \"quoted\"", catchRow[header.indexOf("notes")])
        assertEquals("12.345 kg", catchRow[header.indexOf("weight_kg")])
        val summary = rows.first { it[0] == "SUMMARY" }
        assertEquals("-45.50 DZD", summary[header.indexOf("estimated_result")])

        val empty = TripCsvExporter.export(snapshot(catches = emptyList(), expenses = emptyList(), sales = emptyList()).copy(
            summary = TripFinancialSummary(
                tripId = "trip-1", currencyCode = "DZD", totalRevenueMinor = 0,
                totalOperatingCostMinor = 0, estimatedResultMinor = 0,
                catchCount = 0, expenseCount = 0, saleCount = 0, totalCatchWeightGrams = 0,
            ),
        ))
        val emptyRows = parseCsv(empty)
        assertEquals(listOf("TRIP", "SUMMARY"), emptyRows.drop(1).map { it[0] })
        assertEquals("0.00 DZD", emptyRows.last()[emptyRows.first().indexOf("estimated_result")])
    }

    @Test
    fun writerHandlesSuccessNullAndFailingStreams() = runBlocking {
        val out = ByteArrayOutputStream()
        assertTrue(ReportCsvWriter.write("a,b\r\n") { out })
        assertEquals("a,b\r\n", out.toString("UTF-8"))

        assertFalse(ReportCsvWriter.write("a,b") { null })
        val failing = object : OutputStream() {
            override fun write(b: Int) = throw IOException("disk full")
        }
        assertFalse(ReportCsvWriter.write("a,b") { failing })
    }
}
