package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode

sealed interface TripValidationResult {
    data class Valid(val input: TripInput) : TripValidationResult
    data class Invalid(val errors: List<FieldError>) : TripValidationResult
}

object TripValidator {
    private const val MAX_GENERAL_AREA_LENGTH = 120
    private const val MAX_NOTES_LENGTH = 1000

    fun validate(input: TripInput): TripValidationResult {
        val errors = mutableListOf<FieldError>()
        val vesselId = input.vesselId.trim()
        if (vesselId.isEmpty()) errors += FieldError("vesselId", ValidationCode.REQUIRED)
        if (input.departureAt <= 0L) errors += FieldError("departureAt", ValidationCode.OUT_OF_RANGE)
        if (
            input.returnAt != null &&
            input.departureAt > 0L &&
            input.returnAt < input.departureAt
        ) {
            errors += FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE)
        }

        val generalArea = input.generalArea?.trim()?.takeIf { it.isNotEmpty() }
        if (generalArea != null && generalArea.length > MAX_GENERAL_AREA_LENGTH) {
            errors += FieldError("generalArea", ValidationCode.TOO_LONG)
        }
        val notes = input.notes?.trim()?.takeIf { it.isNotEmpty() }
        if (notes != null && notes.length > MAX_NOTES_LENGTH) {
            errors += FieldError("notes", ValidationCode.TOO_LONG)
        }

        return if (errors.isEmpty()) {
            TripValidationResult.Valid(
                TripInput(
                    vesselId = vesselId,
                    departureAt = input.departureAt,
                    returnAt = input.returnAt,
                    generalArea = generalArea,
                    notes = notes,
                ),
            )
        } else {
            TripValidationResult.Invalid(errors)
        }
    }

    fun validateStoredTrip(
        trip: Trip,
        vesselIsActiveInBusiness: Boolean,
    ): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        if (!vesselIsActiveInBusiness) errors += FieldError("vesselId", ValidationCode.INVALID_FORMAT)
        if (trip.captainId.isNullOrBlank()) errors += FieldError("captainId", ValidationCode.REQUIRED)
        if (trip.departureAt <= 0L) errors += FieldError("departureAt", ValidationCode.OUT_OF_RANGE)
        if (trip.returnAt != null && trip.departureAt > 0L && trip.returnAt < trip.departureAt) {
            errors += FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE)
        }
        return errors
    }

    fun validateSubmissionEntries(
        catchCount: Int,
        saleCount: Int,
    ): List<FieldError> {
        val errors = mutableListOf<FieldError>()
        if (catchCount <= 0) errors += FieldError("catches", ValidationCode.REQUIRED)
        if (saleCount <= 0) errors += FieldError("sales", ValidationCode.REQUIRED)
        return errors
    }
}
