package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthSessionMissingException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import java.io.IOException

/**
 * Maps backend exceptions to safe contract errors. Raw backend messages are never returned.
 */
object AuthErrorMapper {

    fun mapException(throwable: Throwable): AppError = when (throwable) {
        is AuthRestException -> throwable.errorCode?.let(::mapAuthErrorCode) ?: AppError.Unexpected
        is AuthSessionMissingException -> AppError.AuthenticationRequired
        is RestException -> mapPostgrestRestException(throwable)
        is HttpRequestException, is IOException -> AppError.NetworkRequired
        else -> AppError.Unexpected
    }

    private fun mapAuthErrorCode(code: AuthErrorCode): AppError = when (code) {
        AuthErrorCode.InvalidCredentials -> AppError.InvalidCredentials
        AuthErrorCode.EmailNotConfirmed -> AppError.AuthenticationRequired
        AuthErrorCode.EmailExists,
        AuthErrorCode.UserAlreadyExists,
        -> AppError.Validation(listOf(FieldError("email", ValidationCode.DUPLICATE_NAME)))
        AuthErrorCode.WeakPassword -> AppError.Validation(listOf(FieldError("password", ValidationCode.OUT_OF_RANGE)))
        AuthErrorCode.EmailAddressInvalid ->
            AppError.Validation(listOf(FieldError("email", ValidationCode.INVALID_FORMAT)))
        AuthErrorCode.ReauthenticationNeeded -> AppError.AuthenticationRequired
        else -> AppError.Unexpected
    }

    private fun mapPostgrestRestException(exception: RestException): AppError {
        val description = exception.description.orEmpty().lowercase()
        val errorCode = exception.error.orEmpty().lowercase()
        val combined = "$errorCode $description"
        return when {
            "already_registered" in combined -> AppError.PermissionDenied
            "invalid_invite" in combined ->
                AppError.Validation(listOf(FieldError("inviteCode", ValidationCode.INVALID_INVITE)))
            "invalid_full_name" in combined ->
                AppError.Validation(listOf(FieldError("fullName", ValidationCode.INVALID_FORMAT)))
            "invalid_business_name" in combined ->
                AppError.Validation(listOf(FieldError("businessName", ValidationCode.INVALID_FORMAT)))
            "invalid_currency_code" in combined ->
                AppError.Validation(listOf(FieldError("currencyCode", ValidationCode.INVALID_FORMAT)))
            "permission_denied" in combined || exception.statusCode == 403 -> AppError.PermissionDenied
            "authentication_required" in combined || exception.statusCode == 401 ->
                AppError.AuthenticationRequired
            exception.statusCode == 503 -> AppError.NetworkRequired
            else -> AppError.Unexpected
        }
    }

    fun syncErrorFor(error: AppError): SyncErrorCode = when (error) {
        is AppError.Validation -> SyncErrorCode.VALIDATION
        AppError.InvalidCredentials,
        AppError.AuthenticationRequired,
        -> SyncErrorCode.AUTH
        AppError.PermissionDenied -> SyncErrorCode.FORBIDDEN
        AppError.NetworkRequired -> SyncErrorCode.NETWORK
        is AppError.Conflict -> SyncErrorCode.CONFLICT
        else -> SyncErrorCode.UNKNOWN
    }
}
