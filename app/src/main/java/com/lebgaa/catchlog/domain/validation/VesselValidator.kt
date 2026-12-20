package com.lebgaa.catchlog.domain.validation

import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode

sealed interface VesselValidationResult {
    data class Valid(val input: VesselInput) : VesselValidationResult
    data class Invalid(val errors: List<FieldError>) : VesselValidationResult
}

object VesselValidator {
    private const val MAX_NAME_LENGTH = 80
    private const val MAX_REGISTRATION_LENGTH = 40
    private const val MAX_NOTES_LENGTH = 500

    fun validate(input: VesselInput): VesselValidationResult {
        val errors = mutableListOf<FieldError>()
        val name = input.name.trim()
        if (name.isEmpty()) errors += FieldError("name", ValidationCode.REQUIRED)
        if (name.length > MAX_NAME_LENGTH) errors += FieldError("name", ValidationCode.TOO_LONG)

        val registration = input.registrationNumber?.trim()?.takeIf { it.isNotEmpty() }
        if (registration != null && registration.length > MAX_REGISTRATION_LENGTH) {
            errors += FieldError("registrationNumber", ValidationCode.TOO_LONG)
        }

        val notes = input.notes?.trim()?.takeIf { it.isNotEmpty() }
        if (notes != null && notes.length > MAX_NOTES_LENGTH) {
            errors += FieldError("notes", ValidationCode.TOO_LONG)
        }

        return if (errors.isEmpty()) {
            VesselValidationResult.Valid(
                VesselInput(
                    name = name,
                    registrationNumber = registration,
                    notes = notes,
                ),
            )
        } else {
            VesselValidationResult.Invalid(errors)
        }
    }
}
