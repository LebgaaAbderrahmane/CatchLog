package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryValidatorsTest {

    @Test
    fun validCatchTrimsSpeciesAndBlanksOptionalFields() {
        val valid = EntryValidator.validateCatch(
            CatchInput(
                species = "  Sardine  ",
                weightGrams = 5_000L,
                qualityGrade = "  A  ",
                notes = "   ",
            ),
        ) as CatchValidationResult.Valid
        assertEquals("Sardine", valid.input.species)
        assertEquals(5_000L, valid.input.weightGrams)
        assertEquals("A", valid.input.qualityGrade)
        assertNull(valid.input.notes)
    }

    @Test
    fun catchRejectsMissingSpeciesAndNonPositiveWeightAndLongText() {
        val invalid = EntryValidator.validateCatch(
            CatchInput(
                species = " ",
                weightGrams = 0L,
                qualityGrade = "g".repeat(33),
                notes = "n".repeat(501),
            ),
        ) as CatchValidationResult.Invalid
        assertEquals(
            listOf(
                FieldError("species", ValidationCode.REQUIRED),
                FieldError("weightGrams", ValidationCode.OUT_OF_RANGE),
                FieldError("qualityGrade", ValidationCode.TOO_LONG),
                FieldError("notes", ValidationCode.TOO_LONG),
            ),
            invalid.errors,
        )

        val tooLong = EntryValidator.validateCatch(
            CatchInput("s".repeat(81), -5L, null, null),
        ) as CatchValidationResult.Invalid
        assertEquals(
            listOf(
                FieldError("species", ValidationCode.TOO_LONG),
                FieldError("weightGrams", ValidationCode.OUT_OF_RANGE),
            ),
            tooLong.errors,
        )
    }

    @Test
    fun catchAcceptsExactContractBoundaries() {
        val valid = EntryValidator.validateCatch(
            CatchInput(
                species = "s".repeat(80),
                weightGrams = 1L,
                qualityGrade = "g".repeat(32),
                notes = "n".repeat(500),
            ),
        )
        assertEquals(true, valid is CatchValidationResult.Valid)
    }

    @Test
    fun validExpenseTrimsNoteAndBlanksIt() {
        val valid = EntryValidator.validateExpense(
            ExpenseInput(
                category = ExpenseCategory.BAIT,
                amountMinor = 2_500L,
                note = "  ",
                incurredAt = 10_000L,
            ),
        ) as ExpenseValidationResult.Valid
        assertEquals(ExpenseCategory.BAIT, valid.input.category)
        assertNull(valid.input.note)

        val withNote = EntryValidator.validateExpense(
            ExpenseInput(ExpenseCategory.FUEL, 1L, "  diesel  ", 1L),
        ) as ExpenseValidationResult.Valid
        assertEquals("diesel", withNote.input.note)
    }

    @Test
    fun expenseRejectsNonPositiveAmountTimestampAndLongNote() {
        val invalid = EntryValidator.validateExpense(
            ExpenseInput(
                category = ExpenseCategory.OTHER,
                amountMinor = 0L,
                note = "n".repeat(301),
                incurredAt = 0L,
            ),
        ) as ExpenseValidationResult.Invalid
        assertEquals(
            listOf(
                FieldError("amountMinor", ValidationCode.OUT_OF_RANGE),
                FieldError("note", ValidationCode.TOO_LONG),
                FieldError("incurredAt", ValidationCode.OUT_OF_RANGE),
            ),
            invalid.errors,
        )
    }

    @Test
    fun validSaleTrimsSpeciesAndBuyerNameAndBlanksBuyer() {
        val valid = EntryValidator.validateSale(
            SaleInput(
                species = "  Tuna ",
                weightGrams = 12_000L,
                buyerName = "  Port Market  ",
                totalAmountMinor = 9_900L,
                soldAt = 20_000L,
            ),
        ) as SaleValidationResult.Valid
        assertEquals("Tuna", valid.input.species)
        assertEquals("Port Market", valid.input.buyerName)

        val noBuyer = EntryValidator.validateSale(
            SaleInput("Tuna", 1L, "   ", 1L, 1L),
        ) as SaleValidationResult.Valid
        assertNull(noBuyer.input.buyerName)
    }

    @Test
    fun saleRejectsRequiredLimitsAndNonPositiveValues() {
        val invalid = EntryValidator.validateSale(
            SaleInput(
                species = " ",
                weightGrams = 0L,
                buyerName = "b".repeat(81),
                totalAmountMinor = 0L,
                soldAt = 0L,
            ),
        ) as SaleValidationResult.Invalid
        assertEquals(
            listOf(
                FieldError("species", ValidationCode.REQUIRED),
                FieldError("weightGrams", ValidationCode.OUT_OF_RANGE),
                FieldError("buyerName", ValidationCode.TOO_LONG),
                FieldError("totalAmountMinor", ValidationCode.OUT_OF_RANGE),
                FieldError("soldAt", ValidationCode.OUT_OF_RANGE),
            ),
            invalid.errors,
        )
    }
}
