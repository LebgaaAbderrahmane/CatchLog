package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Supplies the authenticated user's cached business membership to local repositories.
 * Membership is derived only from session + cached profile (never caller-supplied IDs).
 */
class AuthMembershipProvider(
    private val authRepository: AuthRepository,
) : MembershipProvider {
    override fun observeMembership(): Flow<ActiveMembership?> = combine(
        authRepository.observeSession(),
        authRepository.observeProfile(),
    ) { session, profile ->
        if (
            session is SessionState.Authenticated &&
            profile != null &&
            profile.id == session.userId &&
            profile.businessId != null &&
            profile.role != null
        ) {
            ActiveMembership(
                userId = session.userId,
                businessId = profile.businessId,
                role = profile.role,
            )
        } else {
            null
        }
    }

    override suspend fun currentMembership(): ActiveMembership? = observeMembership().first()
}
