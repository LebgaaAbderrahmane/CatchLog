package com.lebgaa.catchlog.domain.common

import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.flow.Flow

data class ActiveMembership(
    val userId: String,
    val businessId: String,
    val role: UserRole,
)

/**
 * Narrow boundary between cached session/membership state and local repositories.
 *
 * Role B's `CL-012` session/membership implementation supplies this from the
 * authenticated session and cached profile. It emits/returns null when the user
 * is unauthenticated or has no assigned business.
 */
interface MembershipProvider {
    fun observeMembership(): Flow<ActiveMembership?>
    suspend fun currentMembership(): ActiveMembership?
}
