package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode

sealed interface CatchValidationResult {
    data class Valid(val input: CatchInput) : CatchValidationResult
    data class Invalid(val errors: List<FieldError>) : CatchValidationResult
}

sealed interface ExpenseValidationResult {
    data class Valid(val input: ExpenseInput) : ExpenseValidationResult
    data class Invalid(val errors: List<FieldError>) : ExpenseValidationResult
}

sealed interface SaleValidationResult {
    data class Valid(val input: SaleInput) : SaleValidationResult
    data class Invalid(val errors: List<FieldError>) : SaleValidationResult
}

/**
 * Pure validation/normalization for trip child entries matching
 * docs/16_MVP_CONTRACT.md. Field names are the canonical input properties.
 */
object EntryValidator {
    const val SPECIES_MAX_LENGTH = 80
    const val QUALITY_GRADE_MAX_LENGTH = 32
    const val CATCH_NOTES_MAX_LENGTH = 500
    const val EXPENSE_NOTE_MAX_LENGTH = 300
    const val BUYER_NAME_MAX_LENGTH = 80

    fun validateCatch(input: CatchInput): CatchValidationResult {
        val errors = mutableListOf<FieldError>()
        val species = input.species.trim()
        when {
            species.isEmpty() -> errors += FieldError("species", ValidationCode.REQUIRED)
            species.length > SPECIES_MAX_LENGTH ->
                errors += FieldError("species", ValidationCode.TOO_LONG)
        }
        if (input.weightGrams <= 0L) {
            errors += FieldError("weightGrams", ValidationCode.OUT_OF_RANGE)
        }
        val qualityGrade = input.qualityGrade?.trim()?.takeIf { it.isNotEmpty() }
        if (qualityGrade != null && qualityGrade.length > QUALITY_GRADE_MAX_LENGTH) {
            errors += FieldError("qualityGrade", ValidationCode.TOO_LONG)
        }
        val notes = input.notes?.trim()?.takeIf { it.isNotEmpty() }
        if (notes != null && notes.length > CATCH_NOTES_MAX_LENGTH) {
            errors += FieldError("notes", ValidationCode.TOO_LONG)
        }

        return if (errors.isEmpty()) {
            CatchValidationResult.Valid(
                CatchInput(
                    species = species,
                    weightGrams = input.weightGrams,
                    qualityGrade = qualityGrade,
                    notes = notes,
                ),
            )
        } else {
            CatchValidationResult.Invalid(errors)
        }
    }

    fun validateExpense(input: ExpenseInput): ExpenseValidationResult {
        val errors = mutableListOf<FieldError>()
        if (input.amountMinor <= 0L) {
            errors += FieldError("amountMinor", ValidationCode.OUT_OF_RANGE)
        }
        val note = input.note?.trim()?.takeIf { it.isNotEmpty() }
        if (note != null && note.length > EXPENSE_NOTE_MAX_LENGTH) {
            errors += FieldError("note", ValidationCode.TOO_LONG)
        }
        if (input.incurredAt <= 0L) {
            errors += FieldError("incurredAt", ValidationCode.OUT_OF_RANGE)
        }

        return if (errors.isEmpty()) {
            ExpenseValidationResult.Valid(
                ExpenseInput(
                    category = input.category,
                    amountMinor = input.amountMinor,
                    note = note,
                    incurredAt = input.incurredAt,
                ),
            )
        } else {
            ExpenseValidationResult.Invalid(errors)
        }
    }

    fun validateSale(input: SaleInput): SaleValidationResult {
        val errors = mutableListOf<FieldError>()
        val species = input.species.trim()
        when {
            species.isEmpty() -> errors += FieldError("species", ValidationCode.REQUIRED)
            species.length > SPECIES_MAX_LENGTH ->
                errors += FieldError("species", ValidationCode.TOO_LONG)
        }
        if (input.weightGrams <= 0L) {
            errors += FieldError("weightGrams", ValidationCode.OUT_OF_RANGE)
        }
        val buyerName = input.buyerName?.trim()?.takeIf { it.isNotEmpty() }
        if (buyerName != null && buyerName.length > BUYER_NAME_MAX_LENGTH) {
            errors += FieldError("buyerName", ValidationCode.TOO_LONG)
        }
        if (input.totalAmountMinor <= 0L) {
            errors += FieldError("totalAmountMinor", ValidationCode.OUT_OF_RANGE)
        }
        if (input.soldAt <= 0L) {
            errors += FieldError("soldAt", ValidationCode.OUT_OF_RANGE)
        }

        return if (errors.isEmpty()) {
            SaleValidationResult.Valid(
                SaleInput(
                    species = species,
                    weightGrams = input.weightGrams,
                    buyerName = buyerName,
                    totalAmountMinor = input.totalAmountMinor,
                    soldAt = input.soldAt,
                ),
            )
        } else {
            SaleValidationResult.Invalid(errors)
        }
    }
}
