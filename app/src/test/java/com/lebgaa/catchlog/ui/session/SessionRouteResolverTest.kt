package com.lebgaa.catchlog.ui.session

import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionRouteResolverTest {

    private fun profile(userId: String, businessId: String?, role: UserRole?): UserProfile =
        UserProfile(
            id = userId,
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
    fun resolvesLoadingAndSignedOutStates() {
        assertEquals(
            AppSessionRoute.Loading,
            SessionRouteResolver.resolve(SessionState.Loading, null),
        )
        assertEquals(
            AppSessionRoute.Auth,
            SessionRouteResolver.resolve(SessionState.Unauthenticated, null),
        )
    }

    @Test
    fun resolvesRoleAwareLandingOnlyForMatchingProfile() {
        val session = SessionState.Authenticated("user-1", "user@example.test")
        assertEquals(
            AppSessionRoute.OwnerHome,
            SessionRouteResolver.resolve(session, profile("user-1", "biz-1", UserRole.OWNER)),
        )
        assertEquals(
            AppSessionRoute.CaptainHome,
            SessionRouteResolver.resolve(session, profile("user-1", "biz-1", UserRole.CAPTAIN)),
        )
        assertEquals(
            AppSessionRoute.MembershipSetup,
            SessionRouteResolver.resolve(session, null),
        )
        assertEquals(
            AppSessionRoute.MembershipSetup,
            SessionRouteResolver.resolve(session, profile("other-user", "biz-1", UserRole.OWNER)),
        )
    }

    @Test
    fun resolvesUnassignedCaptainsToProfileOnly() {
        val session = SessionState.Authenticated("captain-1", "captain@example.test")
        assertEquals(
            AppSessionRoute.Unassigned,
            SessionRouteResolver.resolve(session, profile("captain-1", null, null)),
        )
    }
}
