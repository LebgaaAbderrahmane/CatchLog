package com.lebgaa.catchlog.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormParsersTest {

    @Test
    fun positiveWholeNumberParsingRejectsBlankInvalidAndNonPositiveValues() {
        assertEquals(42L, FormParsers.parsePositiveWholeNumber(" 42 "))
        assertNull(FormParsers.parsePositiveWholeNumber(""))
        assertNull(FormParsers.parsePositiveWholeNumber("0"))
        assertNull(FormParsers.parsePositiveWholeNumber("-1"))
        assertNull(FormParsers.parsePositiveWholeNumber("12.5"))
        assertNull(FormParsers.parsePositiveWholeNumber("99999999999999999999999"))
    }

    @Test
    fun strictUtcDateTimeParsingAndDisplayFormatting() {
        val millis = FormParsers.parseUtcDateTimeMillis("2026-12-20 08:30")
        assertEquals("2026-12-20 08:30", millis?.let(FormParsers::formatUtcDateTime))
        assertNull(FormParsers.parseUtcDateTimeMillis("2026-12-20 25:00"))
        assertEquals("123.40 DZD", DisplayFormat.formatMoneyMinor(12340L, "DZD"))
        assertEquals("-12.05 DZD", DisplayFormat.formatMoneyMinor(-1205L, "DZD"))
        assertEquals("2 kg", DisplayFormat.formatWeightKilograms(2000L))
        assertEquals("1.25 kg", DisplayFormat.formatWeightKilograms(1250L))
        assertEquals("1.005 kg", DisplayFormat.formatWeightKilograms(1005L))
        assertEquals(1200L, FormParsers.parseMoneyToMinorUnits("12"))
        assertEquals(1250L, FormParsers.parseMoneyToMinorUnits("12.5"))
        assertEquals(1250L, FormParsers.parseMoneyToMinorUnits(" 12.50 "))
        assertEquals(0L, FormParsers.parseMoneyToMinorUnits("0.00"))
        assertNull(FormParsers.parseMoneyToMinorUnits("12.345"))
        assertNull(FormParsers.parseMoneyToMinorUnits("-1.00"))
        assertNull(FormParsers.parseMoneyToMinorUnits("1,50"))
        assertNull(FormParsers.parseMoneyToMinorUnits("abc"))
        assertNull(FormParsers.parseMoneyToMinorUnits("999999999999999999999"))
        assertEquals("12.50", FormParsers.formatMinorForInput(1250L))
        assertEquals("0.05", FormParsers.formatMinorForInput(5L))
    }

    @Test
    fun strictUtcDateParsingRejectsImpossibleDatesAndRoundTrips() {
        val epochMillis = FormParsers.parseUtcDateMillis("2026-12-20")
        assertEquals("2026-12-20", epochMillis?.let(FormParsers::formatUtcDate))
        assertNull(FormParsers.parseUtcDateMillis("2026-02-30"))
        assertNull(FormParsers.parseUtcDateMillis("20-12-2026"))
        assertNull(FormParsers.parseUtcDateMillis(""))
    }
}
