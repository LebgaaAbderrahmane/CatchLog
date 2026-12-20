package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.result.AppError

/** Maps any contract error to the safe sync metadata code; raw payloads are never stored. */
fun AppError.toSyncErrorCode(): SyncErrorCode = when (this) {
    is AppError.Sync -> reason
    is AppError.Validation, is AppError.InvalidTripState -> SyncErrorCode.VALIDATION
    AppError.InvalidCredentials, AppError.AuthenticationRequired -> SyncErrorCode.AUTH
    AppError.PermissionDenied -> SyncErrorCode.FORBIDDEN
    AppError.NetworkRequired -> SyncErrorCode.NETWORK
    is AppError.Conflict -> SyncErrorCode.CONFLICT
    AppError.NotFound, AppError.VesselInUse, AppError.Unexpected -> SyncErrorCode.UNKNOWN
}
