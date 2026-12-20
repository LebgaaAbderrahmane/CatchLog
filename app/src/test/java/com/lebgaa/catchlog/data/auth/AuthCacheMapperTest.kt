package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthCacheMapperTest {

    @Test
    fun parsesPostgrestTimestampsAndRoles() {
        val timestamp = AuthCacheMapper.parseRemoteTimestamp("2026-12-20T09:48:54.264477+00:00", 0L)
        assertEquals(1_797_760_134_264L, timestamp)
        assertEquals(UserRole.OWNER, AuthCacheMapper.parseRole("OWNER"))
        assertEquals(UserRole.CAPTAIN, AuthCacheMapper.parseRole("CAPTAIN"))
        assertNull(AuthCacheMapper.parseRole("ADMIN"))
        assertEquals(123L, AuthCacheMapper.parseRemoteTimestamp("not-a-date", 123L))
    }

    @Test
    fun mapsRemoteProfileAndBusinessToCleanDomainModels() {
        val profile = AuthCacheMapper.toProfile(
            RemoteProfile(
                id = "user-1",
                fullName = "  Owner One ",
                phone = "  ",
                businessId = "business-1",
                role = "OWNER",
                createdAt = "2026-12-20T09:00:00Z",
                updatedAt = "2026-12-20T09:05:00Z",
            ),
            now = 999L,
        )
        assertEquals("Owner One", profile.fullName)
        assertNull(profile.phone)
        assertEquals(UserRole.OWNER, profile.role)
        assertEquals(SyncState.CLEAN, profile.syncState)
        assertEquals(999L, profile.localUpdatedAt)
        assertEquals("2026-12-20T09:00:00Z".let { java.time.Instant.parse(it).toEpochMilli() }, profile.createdAt)

        val business = AuthCacheMapper.toBusiness(
            RemoteBusiness(
                id = "business-1",
                ownerId = "user-1",
                name = " Business One ",
                currencyCode = "dzd",
                createdAt = "2026-12-20T09:00:00Z",
                updatedAt = "2026-12-20T09:05:00Z",
            ),
            now = 999L,
        )
        assertEquals("Business One", business.name)
        assertEquals("DZD", business.currencyCode)
        assertEquals(SyncState.CLEAN, business.syncState)
        assertEquals(999L, business.localUpdatedAt)
    }
}
