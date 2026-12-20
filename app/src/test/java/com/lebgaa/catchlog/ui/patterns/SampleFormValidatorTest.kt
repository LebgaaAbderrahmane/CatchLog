package com.lebgaa.catchlog.ui.patterns

import com.lebgaa.catchlog.domain.result.ValidationCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleFormValidatorTest {

    @Test
    fun blankInputsReturnRequiredErrorsForEachField() {
        val errors = SampleFormValidator.validate("", "", "")
        assertEquals(3, errors.size)
        assertTrue(errors.all { it.code == ValidationCode.REQUIRED })
        assertEquals(setOf("name", "quantity", "date"), errors.map { it.field }.toSet())
    }

    @Test
    fun invalidNumberAndDateReturnFormatOrRangeErrors() {
        val errors = SampleFormValidator.validate(
            name = "Sample",
            quantity = "-4",
            date = "2026-02-30",
        ).associateBy { it.field }
        assertEquals(ValidationCode.OUT_OF_RANGE, errors["quantity"]?.code)
        assertEquals(ValidationCode.INVALID_FORMAT, errors["date"]?.code)
    }

    @Test
    fun validInputPasses() {
        val errors = SampleFormValidator.validate("  Sample  ", " 42 ", "2026-12-20")
        assertTrue(errors.isEmpty())
        assertFalse(errors.isNotEmpty())
    }
}
