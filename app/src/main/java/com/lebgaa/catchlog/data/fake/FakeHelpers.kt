package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode

internal fun failure(error: AppError): AppResult.Failure = AppResult.Failure(error)

internal fun validationFailure(
    vararg errors: Pair<String, ValidationCode>,
): AppResult.Failure = AppResult.Failure(
    AppError.Validation(errors.map { FieldError(it.first, it.second) }),
)

internal fun normalizeRequired(raw: String): String = raw.trim()

internal fun normalizeOptional(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }
