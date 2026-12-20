package com.lebgaa.catchlog.ui.patterns

import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.ui.common.FormParsers

object SampleFormValidator {
    const val NAME_MAX_LENGTH = 40

    fun validate(
        name: String,
        quantity: String,
        date: String,
    ): List<FieldError> {
        val errors = mutableListOf<FieldError>()

        val trimmedName = name.trim()
        when {
            trimmedName.isEmpty() -> errors += FieldError("name", ValidationCode.REQUIRED)
            trimmedName.length > NAME_MAX_LENGTH -> errors += FieldError("name", ValidationCode.TOO_LONG)
        }

        val trimmedQuantity = quantity.trim()
        when {
            trimmedQuantity.isEmpty() -> errors += FieldError("quantity", ValidationCode.REQUIRED)
            trimmedQuantity.toLongOrNull() == null -> errors += FieldError("quantity", ValidationCode.INVALID_FORMAT)
            FormParsers.parsePositiveWholeNumber(trimmedQuantity) == null ->
                errors += FieldError("quantity", ValidationCode.OUT_OF_RANGE)
        }

        val trimmedDate = date.trim()
        when {
            trimmedDate.isEmpty() -> errors += FieldError("date", ValidationCode.REQUIRED)
            FormParsers.parseUtcDateMillis(trimmedDate) == null ->
                errors += FieldError("date", ValidationCode.INVALID_FORMAT)
        }

        return errors
    }
}
