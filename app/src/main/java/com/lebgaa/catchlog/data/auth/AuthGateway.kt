package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

sealed interface AuthSessionSnapshot {
    data object Loading : AuthSessionSnapshot
    data object SignedOut : AuthSessionSnapshot
    data class SignedIn(val userId: String, val email: String) : AuthSessionSnapshot
    data object RefreshFailed : AuthSessionSnapshot
}

data class SignedInUser(
    val userId: String,
    val email: String,
)

sealed interface AuthSignUpOutcome {
    data class SignedIn(val user: SignedInUser) : AuthSignUpOutcome
    data class ConfirmationRequired(val email: String) : AuthSignUpOutcome
}

@Serializable
data class RemoteProfile(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val phone: String? = null,
    @SerialName("business_id") val businessId: String? = null,
    val role: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class RemoteBusiness(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    val name: String,
    @SerialName("currency_code") val currencyCode: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class RegistrationResponseDto(
    @SerialName("profile_id") val profileId: String,
    @SerialName("business_id") val businessId: String? = null,
    @SerialName("full_name") val fullName: String,
    val phone: String? = null,
    val role: String? = null,
    @SerialName("business_name") val businessName: String? = null,
    @SerialName("business_owner_id") val businessOwnerId: String? = null,
    @SerialName("currency_code") val currencyCode: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
) {
    fun toRemoteAccount(): RemoteAccount {
        val profile = RemoteProfile(
            id = profileId,
            fullName = fullName,
            phone = phone,
            businessId = businessId,
            role = role,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
        val business = if (
            businessId != null &&
            businessName != null &&
            businessOwnerId != null &&
            currencyCode != null
        ) {
            RemoteBusiness(
                id = businessId,
                ownerId = businessOwnerId,
                name = businessName,
                currencyCode = currencyCode,
                createdAt = createdAt,
                updatedAt = updatedAt,
            )
        } else {
            null
        }
        return RemoteAccount(profile = profile, business = business)
    }
}

data class RemoteAccount(
    val profile: RemoteProfile,
    val business: RemoteBusiness?,
)

/**
 * Thin adapter boundary around Supabase Auth/PostgREST so repository/session tests can use fakes.
 */
interface AuthGateway {
    fun observeSession(): Flow<AuthSessionSnapshot>

    suspend fun signUpEmail(email: String, password: String): AppResult<AuthSignUpOutcome>
    suspend fun signInEmail(email: String, password: String): AppResult<SignedInUser>

    suspend fun registerOwner(
        fullName: String,
        businessName: String,
        currencyCode: String,
    ): AppResult<RemoteAccount>

    suspend fun registerCaptain(
        fullName: String,
        inviteCode: String,
    ): AppResult<RemoteAccount>

    suspend fun fetchAccount(userId: String): AppResult<RemoteAccount?>

    suspend fun updateProfile(
        userId: String,
        fullName: String,
        phone: String?,
    ): AppResult<RemoteProfile?>

    suspend fun updatePassword(
        email: String,
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit>

    suspend fun signOutLocal()
}
