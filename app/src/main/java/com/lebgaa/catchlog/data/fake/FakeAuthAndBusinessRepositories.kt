package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CaptainInvite
import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.DeleteAccountInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.model.ProfileUpdateInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.flow.Flow

class FakeAuthRepository(
    private val store: FakeCatchLogStore,
) : AuthRepository {

    override fun observeSession(): Flow<SessionState> = store.session

    override fun observeProfile(): Flow<UserProfile?> = store.profile

    override suspend fun registerOwner(input: OwnerRegistrationInput): AppResult<Unit> {
        val errors = validateRegistration(
            fullName = input.fullName,
            email = input.email,
            password = input.password,
        ).toMutableList()
        val businessName = normalizeRequired(input.businessName)
        if (businessName.isEmpty()) errors += "businessName" to ValidationCode.REQUIRED
        if (businessName.length > 100) errors += "businessName" to ValidationCode.TOO_LONG
        val currency = input.currencyCode.trim().uppercase()
        if (!Regex("^[A-Z]{3}$").matches(currency)) errors += "currencyCode" to ValidationCode.INVALID_FORMAT
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        if (!store.isOnline) return failure(AppError.NetworkRequired)

        val now = store.now()
        val userId = store.newId()
        val businessId = store.newId()
        val email = input.email.trim()
        store.clearLocalData()
        store.profile.value = UserProfile(
            id = userId,
            fullName = normalizeRequired(input.fullName),
            phone = null,
            businessId = businessId,
            role = UserRole.OWNER,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        store.business.value = Business(
            id = businessId,
            ownerId = userId,
            name = businessName,
            currencyCode = currency,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        store.session.value = SessionState.Authenticated(userId, email)
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun registerCaptain(input: CaptainRegistrationInput): AppResult<Unit> {
        val errors = validateRegistration(
            fullName = input.fullName,
            email = input.email,
            password = input.password,
        ).toMutableList()
        val invite = normalizeRequired(input.inviteCode).uppercase()
        if (invite.isEmpty()) errors += "inviteCode" to ValidationCode.REQUIRED
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        if (!invite.startsWith("INV")) return failure(AppError.Validation(listOf(
            com.lebgaa.catchlog.domain.result.FieldError("inviteCode", ValidationCode.INVALID_INVITE),
        )))
        if (!store.isOnline) return failure(AppError.NetworkRequired)

        val now = store.now()
        val userId = store.newId()
        val existingBusiness = store.business.value
        val business = existingBusiness ?: Business(
            id = store.newId(),
            ownerId = "owner-demo",
            name = "Demo Business",
            currencyCode = "DZD",
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        store.clearLocalData()
        store.business.value = business
        store.profile.value = UserProfile(
            id = userId,
            fullName = normalizeRequired(input.fullName),
            phone = null,
            businessId = business.id,
            role = UserRole.CAPTAIN,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        store.session.value = SessionState.Authenticated(userId, input.email.trim())
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun login(email: String, password: String): AppResult<Unit> {
        val normalizedEmail = email.trim()
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        if (normalizedEmail.isEmpty()) errors += "email" to ValidationCode.REQUIRED
        if (password.isEmpty()) errors += "password" to ValidationCode.REQUIRED
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        if (!store.isOnline) return failure(AppError.NetworkRequired)
        if (normalizedEmail.equals("wrong@example.com", ignoreCase = true) || password == "wrong-password") {
            return failure(AppError.InvalidCredentials)
        }

        val now = store.now()
        val existingProfile = store.profile.value
        val profile = existingProfile ?: UserProfile(
            id = store.newId(),
            fullName = "Demo Owner",
            phone = null,
            businessId = store.business.value?.id ?: store.newId(),
            role = UserRole.OWNER,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        store.profile.value = profile
        if (store.business.value == null) {
            store.business.value = Business(
                id = profile.businessId ?: store.newId(),
                ownerId = profile.id,
                name = "Demo Business",
                currencyCode = "DZD",
                createdAt = now,
                localUpdatedAt = now,
                remoteUpdatedAt = now,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            )
        }
        store.session.value = SessionState.Authenticated(profile.id, normalizedEmail)
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun logout(): AppResult<Unit> {
        store.session.value = SessionState.Unauthenticated
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun updateProfile(input: ProfileUpdateInput): AppResult<UserProfile> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        val fullName = normalizeRequired(input.fullName)
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        if (fullName.isEmpty()) errors += "fullName" to ValidationCode.REQUIRED
        if (fullName.length > 80) errors += "fullName" to ValidationCode.TOO_LONG
        val phone = normalizeOptional(input.phone)
        if (phone != null && phone.length > 32) errors += "phone" to ValidationCode.TOO_LONG
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        if (!store.isOnline) return failure(AppError.NetworkRequired)

        val now = store.now()
        val current = store.profile.value ?: return failure(AppError.NotFound)
        val updated = current.copy(
            fullName = fullName,
            phone = phone,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        store.profile.value = updated
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String): AppResult<Unit> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        if (currentPassword.isEmpty()) errors += "currentPassword" to ValidationCode.REQUIRED
        if (newPassword.length !in 8..72) errors += "newPassword" to ValidationCode.OUT_OF_RANGE
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        if (!store.isOnline) return failure(AppError.NetworkRequired)
        return AppResult.Success(Unit)
    }

    override suspend fun deleteAccount(input: DeleteAccountInput): AppResult<Unit> {
        val email = store.currentEmail() ?: return failure(AppError.AuthenticationRequired)
        if (!store.isOnline) return failure(AppError.NetworkRequired)
        if (!input.confirmationEmail.trim().equals(email, ignoreCase = true)) {
            return validationFailure("confirmationEmail" to ValidationCode.INVALID_FORMAT)
        }
        val profile = store.profile.value
        if (profile?.role == UserRole.CAPTAIN) {
            val hasOpenTrips = store.trips.value.any {
                it.captainId == profile.id &&
                    it.deletedAt == null &&
                    (it.status == com.lebgaa.catchlog.domain.model.TripStatus.DRAFT ||
                        it.status == com.lebgaa.catchlog.domain.model.TripStatus.ACTIVE)
            }
            if (hasOpenTrips) return failure(AppError.PermissionDenied)
        }
        store.session.value = SessionState.Unauthenticated
        store.clearLocalData()
        return AppResult.Success(Unit)
    }

    private fun validateRegistration(
        fullName: String,
        email: String,
        password: String,
    ): List<Pair<String, ValidationCode>> {
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        val name = normalizeRequired(fullName)
        if (name.isEmpty()) errors += "fullName" to ValidationCode.REQUIRED
        if (name.length > 80) errors += "fullName" to ValidationCode.TOO_LONG
        val cleanedEmail = email.trim()
        if (cleanedEmail.isEmpty()) errors += "email" to ValidationCode.REQUIRED
        else if (cleanedEmail.length > 254 || !cleanedEmail.contains("@")) {
            errors += "email" to ValidationCode.INVALID_FORMAT
        }
        if (password.length !in 8..72) errors += "password" to ValidationCode.OUT_OF_RANGE
        return errors
    }
}

class FakeBusinessRepository(
    private val store: FakeCatchLogStore,
) : BusinessRepository {
    override fun observeBusiness(): Flow<Business?> = store.business

    override suspend fun createCaptainInvite(): AppResult<CaptainInvite> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isOwner()) return failure(AppError.PermissionDenied)
        if (!store.isOnline) return failure(AppError.NetworkRequired)
        val businessId = store.currentBusinessId() ?: return failure(AppError.NotFound)
        val inviteId = store.newId()
        return AppResult.Success(
            CaptainInvite(
                id = inviteId,
                businessId = businessId,
                code = "INV-${inviteId.replace("-", "").take(8).uppercase()}",
                expiresAt = store.now() + 24 * 60 * 60 * 1000L,
                usedAt = null,
                usedBy = null,
            ),
        )
    }
}
