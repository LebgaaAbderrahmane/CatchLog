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
    fun strictUtcDateParsingRejectsImpossibleDatesAndRoundTrips() {
        val epochMillis = FormParsers.parseUtcDateMillis("2026-12-20")
        assertEquals("2026-12-20", epochMillis?.let(FormParsers::formatUtcDate))
        assertNull(FormParsers.parseUtcDateMillis("2026-02-30"))
        assertNull(FormParsers.parseUtcDateMillis("20-12-2026"))
        assertNull(FormParsers.parseUtcDateMillis(""))
    }
}
