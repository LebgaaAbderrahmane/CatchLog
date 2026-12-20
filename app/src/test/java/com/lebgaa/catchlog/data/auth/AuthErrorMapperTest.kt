package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class AuthErrorMapperTest {

    @Test
    fun mapsNetworkAndSessionFailuresToSafeContractErrors() {
        assertEquals(AppError.NetworkRequired, AuthErrorMapper.mapException(IOException("offline")))
        assertEquals(AppError.Unexpected, AuthErrorMapper.mapException(IllegalStateException("raw")))
    }

    @Test
    fun mapsSafeSyncCategories() {
        assertEquals(
            com.lebgaa.catchlog.domain.model.SyncErrorCode.NETWORK,
            AuthErrorMapper.syncErrorFor(AppError.NetworkRequired),
        )
        assertEquals(
            com.lebgaa.catchlog.domain.model.SyncErrorCode.VALIDATION,
            AuthErrorMapper.syncErrorFor(
                AppError.Validation(listOf(FieldError("email", ValidationCode.INVALID_FORMAT))),
            ),
        )
    }
}
