package com.lebgaa.catchlog.report

import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.TripReportSnapshot
import java.time.Instant
import java.util.Locale

/**
 * Deterministic UTF-8 CSV projection of one authorized TripReportSnapshot.
 * Stable column order, CRLF line endings, ISO-8601 UTC timestamps, exact minor-unit money,
 * integer-gram weights, and spreadsheet-formula mitigation for untrusted text.
 */
object TripCsvExporter {
    private const val CRLF = "\r\n"

    private val header = listOf(
        "record_type", "section", "trip_id", "trip_reference", "status",
        "departure_at", "return_at", "submitted_at", "vessel_id", "vessel_name",
        "captain_id", "captain_name_snapshot", "general_area",
        "entry_id", "species", "weight_grams", "weight_kg", "quality_grade",
        "category", "amount_minor", "amount", "currency_code", "buyer_name",
        "occurred_at", "notes",
        "revenue_minor", "revenue", "operating_cost_minor", "operating_cost",
        "estimated_result_minor", "estimated_result",
        "catch_count", "expense_count", "sale_count",
        "total_catch_weight_grams", "total_catch_weight_kg", "record_count",
    )

    fun export(snapshot: TripReportSnapshot): String {
        val trip = snapshot.trip
        val summary = snapshot.summary
        val currency = summary.currencyCode
        val lines = mutableListOf<String>()
        lines += row(header)

        val base = mutableMapOf<String, String>()
        base["trip_id"] = trip.id
        base["trip_reference"] = trip.tripReference
        base["status"] = trip.status.name
        base["departure_at"] = iso(trip.departureAt)
        base["return_at"] = trip.returnAt?.let(::iso).orEmpty()
        base["submitted_at"] = trip.submittedAt?.let(::iso).orEmpty()
        base["vessel_id"] = trip.vesselId
        base["vessel_name"] = snapshot.vesselName.orEmpty()
        base["captain_id"] = trip.captainId.orEmpty()
        base["captain_name_snapshot"] = trip.captainNameSnapshot
        base["general_area"] = trip.generalArea.orEmpty()

        lines += buildRow(
            base + mapOf("record_type" to "TRIP", "section" to "trip"),
            textFields = setOf(
                "trip_reference", "vessel_name", "captain_name_snapshot", "general_area",
            ),
        )

        val catches = snapshot.entries.catches.sortedWith(compareBy({ it.createdAt }, { it.id }))
        catches.forEach { entry ->
            lines += catchRow(entry, base, currency)
        }

        val expenses = snapshot.entries.expenses.sortedWith(compareBy({ it.createdAt }, { it.id }))
        expenses.forEach { entry ->
            lines += expenseRow(entry, base, currency)
        }

        val sales = snapshot.entries.sales.sortedWith(compareBy({ it.createdAt }, { it.id }))
        sales.forEach { entry ->
            lines += saleRow(entry, base, currency)
        }

        val expenseTotalOrder = ExpenseCategory.entries.associateWith { it.ordinal }
        expenses.groupBy { it.category }
            .toSortedMap(compareBy { expenseTotalOrder[it] ?: Int.MAX_VALUE })
            .forEach { (category, items) ->
                val totalMinor = checkedSum(items.map { it.amountMinor })
                lines += buildRow(
                    base + mapOf(
                        "record_type" to "EXPENSE_TOTAL",
                        "section" to "expense_total",
                        "category" to category.name,
                        "amount_minor" to totalMinor.toString(),
                        "amount" to formatMoney(totalMinor, currency),
                        "currency_code" to currency,
                        "record_count" to items.size.toString(),
                    ),
                    textFields = setOf("currency_code"),
                )
            }

        sales.groupBy { it.species }
            .toSortedMap(compareBy<String> { it.lowercase(Locale.US) }.thenBy { it })
            .forEach { (species, items) ->
                val weight = checkedSum(items.map { it.weightGrams })
                val totalMinor = checkedSum(items.map { it.totalAmountMinor })
                lines += buildRow(
                    base + mapOf(
                        "record_type" to "SALE_TOTAL",
                        "section" to "sale_total",
                        "species" to species,
                        "weight_grams" to weight.toString(),
                        "weight_kg" to formatKg(weight),
                        "amount_minor" to totalMinor.toString(),
                        "amount" to formatMoney(totalMinor, currency),
                        "currency_code" to currency,
                        "record_count" to items.size.toString(),
                    ),
                    textFields = setOf("species", "currency_code"),
                )
            }

        lines += buildRow(
            base + mapOf(
                "record_type" to "SUMMARY",
                "section" to "summary",
                "currency_code" to currency,
                "revenue_minor" to summary.totalRevenueMinor.toString(),
                "revenue" to formatMoney(summary.totalRevenueMinor, currency),
                "operating_cost_minor" to summary.totalOperatingCostMinor.toString(),
                "operating_cost" to formatMoney(summary.totalOperatingCostMinor, currency),
                "estimated_result_minor" to summary.estimatedResultMinor.toString(),
                "estimated_result" to formatMoney(summary.estimatedResultMinor, currency),
                "catch_count" to summary.catchCount.toString(),
                "expense_count" to summary.expenseCount.toString(),
                "sale_count" to summary.saleCount.toString(),
                "total_catch_weight_grams" to summary.totalCatchWeightGrams.toString(),
                "total_catch_weight_kg" to formatKg(summary.totalCatchWeightGrams),
            ),
            textFields = setOf("currency_code"),
        )

        return lines.joinToString(CRLF) + CRLF
    }

    private fun catchRow(
        entry: CatchEntry,
        base: Map<String, String>,
        currency: String,
    ): String = buildRow(
        base + mapOf(
            "record_type" to "CATCH",
            "section" to "catch",
            "entry_id" to entry.id,
            "species" to entry.species,
            "weight_grams" to entry.weightGrams.toString(),
            "weight_kg" to formatKg(entry.weightGrams),
            "quality_grade" to entry.qualityGrade.orEmpty(),
            "occurred_at" to iso(entry.createdAt),
            "notes" to entry.notes.orEmpty(),
            "currency_code" to currency,
        ),
        textFields = setOf("species", "quality_grade", "notes"),
    )

    private fun expenseRow(
        entry: Expense,
        base: Map<String, String>,
        currency: String,
    ): String = buildRow(
        base + mapOf(
            "record_type" to "EXPENSE",
            "section" to "expense",
            "entry_id" to entry.id,
            "category" to entry.category.name,
            "amount_minor" to entry.amountMinor.toString(),
            "amount" to formatMoney(entry.amountMinor, currency),
            "currency_code" to currency,
            "occurred_at" to iso(entry.incurredAt),
            "notes" to entry.note.orEmpty(),
        ),
        textFields = setOf("notes"),
    )

    private fun saleRow(
        entry: Sale,
        base: Map<String, String>,
        currency: String,
    ): String = buildRow(
        base + mapOf(
            "record_type" to "SALE",
            "section" to "sale",
            "entry_id" to entry.id,
            "species" to entry.species,
            "weight_grams" to entry.weightGrams.toString(),
            "weight_kg" to formatKg(entry.weightGrams),
            "amount_minor" to entry.totalAmountMinor.toString(),
            "amount" to formatMoney(entry.totalAmountMinor, currency),
            "currency_code" to currency,
            "buyer_name" to entry.buyerName.orEmpty(),
            "occurred_at" to iso(entry.soldAt),
        ),
        textFields = setOf("species", "buyer_name"),
    )

    private fun row(values: List<String>): String = values.joinToString(",")

    private fun buildRow(
        cells: Map<String, String>,
        textFields: Set<String>,
    ): String = header.joinToString(",") { column ->
        val value = cells[column].orEmpty()
        if (column in textFields) escapeText(value) else escapeRaw(value)
    }

    internal fun escapeRaw(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }
        return if (needsQuotes) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    internal fun escapeText(value: String): String {
        val firstNonWhitespace = value.firstOrNull { !it.isWhitespace() }
        val dangerous = firstNonWhitespace != null && firstNonWhitespace in charArrayOf('=', '+', '-', '@')
        val sanitized = if (dangerous) "'$value" else value
        return escapeRaw(sanitized)
    }

    private fun checkedSum(values: List<Long>): Long {
        var total = 0L
        values.forEach { total = Math.addExact(total, it) }
        return total
    }

    private fun formatMoney(minor: Long, currency: String): String {
        val negative = minor < 0
        val absolute = if (negative) -minor else minor
        val whole = absolute / 100
        val fraction = absolute % 100
        val sign = if (negative) "-" else ""
        return String.format(Locale.US, "%s%d.%02d %s", sign, whole, fraction, currency)
    }

    private fun formatKg(grams: Long): String {
        val negative = grams < 0
        val absolute = if (negative) -grams else grams
        val whole = absolute / 1000
        val remainder = absolute % 1000
        val sign = if (negative) "-" else ""
        if (remainder == 0L) return "$sign$whole kg"
        val fraction = String.format(Locale.US, "%03d", remainder).trimEnd('0')
        return "$sign$whole.$fraction kg"
    }

    private fun iso(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()
}
