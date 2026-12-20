package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthMembershipProviderTest {

    private fun profile(id: String, businessId: String?, role: UserRole?) = UserProfile(
        id = id,
        fullName = "User",
        phone = null,
        businessId = businessId,
        role = role,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )

    @Test
    fun derivesMembershipFromAuthenticatedSessionAndMatchingProfile() = runBlocking {
        val store = FakeCatchLogStore(
            initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
            initialProfile = profile("owner-1", "biz-1", UserRole.OWNER),
        )
        val provider = AuthMembershipProvider(FakeAuthRepository(store))

        val membership = provider.observeMembership().first()
        assertEquals("owner-1", membership?.userId)
        assertEquals("biz-1", membership?.businessId)
        assertEquals(UserRole.OWNER, membership?.role)
        assertEquals(membership, provider.currentMembership())
    }

    @Test
    fun returnsNullWhenSignedOutUnassignedOrProfileBelongsToOtherUser() = runBlocking {
        val signedOut = FakeCatchLogStore(
            initialSession = SessionState.Unauthenticated,
            initialProfile = profile("owner-1", "biz-1", UserRole.OWNER),
        )
        assertNull(AuthMembershipProvider(FakeAuthRepository(signedOut)).observeMembership().first())

        val unassigned = FakeCatchLogStore(
            initialSession = SessionState.Authenticated("captain-1", "captain@example.test"),
            initialProfile = profile("captain-1", null, null),
        )
        assertNull(AuthMembershipProvider(FakeAuthRepository(unassigned)).observeMembership().first())

        val mismatched = FakeCatchLogStore(
            initialSession = SessionState.Authenticated("captain-1", "captain@example.test"),
            initialProfile = profile("owner-1", "biz-1", UserRole.OWNER),
        )
        assertNull(AuthMembershipProvider(FakeAuthRepository(mismatched)).currentMembership())
    }
}
