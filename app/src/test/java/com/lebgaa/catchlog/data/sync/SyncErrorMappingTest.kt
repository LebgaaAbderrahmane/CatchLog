package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.result.AppError
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncErrorMappingTest {
    @Test
    fun mapsContractErrorsToSafeSyncErrorCodes() {
        assertEquals(
            SyncErrorCode.NETWORK,
            AppError.NetworkRequired.toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.AUTH,
            AppError.AuthenticationRequired.toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.AUTH,
            AppError.InvalidCredentials.toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.FORBIDDEN,
            AppError.PermissionDenied.toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.VALIDATION,
            AppError.Validation(emptyList()).toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.CONFLICT,
            AppError.Conflict("trip-1").toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.UNKNOWN,
            AppError.Unexpected.toSyncErrorCode(),
        )
        assertEquals(
            SyncErrorCode.FORBIDDEN,
            AppError.Sync(SyncErrorCode.FORBIDDEN).toSyncErrorCode(),
        )
    }
}
