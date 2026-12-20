package com.lebgaa.catchlog.ui.auth

import androidx.annotation.StringRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.result.AppError

@StringRes
fun AppError.screenMessageRes(): Int? = when (this) {
    is AppError.Validation -> null
    AppError.InvalidCredentials -> R.string.auth_error_invalid_credentials
    AppError.NetworkRequired -> R.string.auth_error_network_required
    AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
    AppError.PermissionDenied -> R.string.auth_error_permission_denied
    else -> R.string.auth_error_unexpected
}
