package com.lebgaa.catchlog.domain.result

import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.TripStatus

sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

enum class ValidationCode {
    REQUIRED,
    TOO_LONG,
    OUT_OF_RANGE,
    INVALID_FORMAT,
    DUPLICATE_NAME,
    INVALID_DATE_RANGE,
    INVALID_INVITE,
}

data class FieldError(
    val field: String,
    val code: ValidationCode,
)

enum class TripOperation {
    EDIT_TRIP,
    DELETE_TRIP,
    START_TRIP,
    SUBMIT_TRIP,
    ADD_CATCH,
    EDIT_CATCH,
    DELETE_CATCH,
    ADD_EXPENSE,
    EDIT_EXPENSE,
    DELETE_EXPENSE,
    ADD_SALE,
    EDIT_SALE,
    DELETE_SALE,
}

sealed interface AppError {
    data class Validation(val fieldErrors: List<FieldError>) : AppError
    data object InvalidCredentials : AppError
    data object AuthenticationRequired : AppError
    data object PermissionDenied : AppError
    data object NotFound : AppError
    data object VesselInUse : AppError
    data object NetworkRequired : AppError
    data class InvalidTripState(
        val currentStatus: TripStatus,
        val operation: TripOperation,
    ) : AppError

    data class Conflict(val tripId: String) : AppError
    data class Sync(val reason: SyncErrorCode) : AppError
    data object Unexpected : AppError
}
