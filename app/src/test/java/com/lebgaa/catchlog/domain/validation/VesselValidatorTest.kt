package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VesselValidatorTest {
    @Test
    fun validInputIsTrimmedAndBlankOptionalFieldsBecomeNull() {
        val result = VesselValidator.validate(
            VesselInput(
                name = "  Boat One  ",
                registrationNumber = "   ",
                notes = "  Main vessel  ",
            ),
        )

        val valid = result as VesselValidationResult.Valid
        assertEquals("Boat One", valid.input.name)
        assertEquals(null, valid.input.registrationNumber)
        assertEquals("Main vessel", valid.input.notes)
    }

    @Test
    fun invalidInputReportsFieldSpecificErrors() {
        val result = VesselValidator.validate(
            VesselInput(
                name = " ",
                registrationNumber = "x".repeat(41),
                notes = "y".repeat(501),
            ),
        )

        val invalid = result as VesselValidationResult.Invalid
        assertEquals(
            listOf(
                FieldError("name", ValidationCode.REQUIRED),
                FieldError("registrationNumber", ValidationCode.TOO_LONG),
                FieldError("notes", ValidationCode.TOO_LONG),
            ),
            invalid.errors,
        )
    }

    @Test
    fun nameLongerThanContractLimitIsRejected() {
        val result = VesselValidator.validate(VesselInput("x".repeat(81), null, null))
        val invalid = result as VesselValidationResult.Invalid
        assertEquals(listOf(FieldError("name", ValidationCode.TOO_LONG)), invalid.errors)
        assertTrue(invalid.errors.isNotEmpty())
    }
}
