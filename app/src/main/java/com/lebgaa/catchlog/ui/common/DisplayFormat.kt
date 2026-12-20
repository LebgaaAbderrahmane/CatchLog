package com.lebgaa.catchlog.ui.common

import java.util.Locale

object DisplayFormat {
    fun formatMoneyMinor(minorUnits: Long, currencyCode: String): String {
        val negative = minorUnits < 0
        val absolute = if (negative) -minorUnits else minorUnits
        val whole = absolute / 100
        val fraction = absolute % 100
        val sign = if (negative) "-" else ""
        return String.format(Locale.US, "%s%d.%02d %s", sign, whole, fraction, currencyCode.trim())
    }

    fun formatWeightKilograms(grams: Long): String {
        val negative = grams < 0
        val absolute = if (negative) -grams else grams
        val whole = absolute / 1000
        val remainder = absolute % 1000
        val sign = if (negative) "-" else ""
        if (remainder == 0L) return "$sign$whole kg"
        val fraction = String.format(Locale.US, "%03d", remainder).trimEnd('0')
        return "$sign$whole.$fraction kg"
    }
}
