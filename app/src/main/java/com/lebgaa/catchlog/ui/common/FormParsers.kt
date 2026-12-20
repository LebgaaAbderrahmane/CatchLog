package com.lebgaa.catchlog.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/**
 * Strict, locale-independent parsing/formatting for small numeric and UTC date form inputs.
 */
object FormParsers {
    private val strictUtcDate: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)
    private val strictUtcDateTime: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)

    fun parsePositiveWholeNumber(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val value = trimmed.toLongOrNull() ?: return null
        return value.takeIf { it > 0 }
    }

    fun parseUtcDateMillis(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDate.parse(trimmed, strictUtcDate)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun formatUtcDate(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneOffset.UTC).toLocalDate().toString()

    fun parseUtcDateTimeMillis(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDateTime.parse(trimmed, strictUtcDateTime)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun formatUtcDateTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC).format(strictUtcDateTime)

    /**
     * Exact two-decimal input conversion to minor units. Excess fractional digits, signs,
     * separators, malformed text, and overflow return null rather than rounding.
     */
    fun parseMoneyToMinorUnits(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split('.')
        if (parts.size > 2) return null
        val wholePart = parts[0]
        if (wholePart.isEmpty() || wholePart.any { !it.isDigit() }) return null
        val fractionPart = if (parts.size == 2) parts[1] else ""
        if (parts.size == 2 && (fractionPart.isEmpty() || fractionPart.length > 2 || fractionPart.any { !it.isDigit() })) {
            return null
        }
        val whole = wholePart.toLongOrNull() ?: return null
        val fraction = if (fractionPart.isEmpty()) 0L else fractionPart.padEnd(2, '0').toLong()
        return try {
            Math.addExact(Math.multiplyExact(whole, 100L), fraction)
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun formatMinorForInput(minorUnits: Long): String {
        val negative = minorUnits < 0
        val absolute = if (negative) -minorUnits else minorUnits
        val whole = absolute / 100
        val fraction = absolute % 100
        val sign = if (negative) "-" else ""
        return "$sign$whole.${fraction.toString().padStart(2, '0')}"
    }
}
