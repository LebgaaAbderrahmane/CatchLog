package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.DeleteAccountInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.model.ProfileUpdateInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.validation.AuthValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Placeholder build adapter used only when public Supabase URL/key are absent.
 * It never claims authentication succeeded and keeps the application launchable.
 */
class UnconfiguredAuthRepository : AuthRepository {
    private val _session = MutableStateFlow<SessionState>(SessionState.Unauthenticated)
    private val _profile = MutableStateFlow<UserProfile?>(null)

    override fun observeSession(): Flow<SessionState> = _session

    override fun observeProfile(): Flow<UserProfile?> = _profile

    override suspend fun registerOwner(input: OwnerRegistrationInput): AppResult<Unit> {
        val errors = AuthValidator.validateOwnerRegistration(input)
        return if (errors.isEmpty()) {
            AppResult.Failure(AppError.NetworkRequired)
        } else {
            AppResult.Failure(AppError.Validation(errors))
        }
    }

    override suspend fun registerCaptain(input: CaptainRegistrationInput): AppResult<Unit> {
        val errors = AuthValidator.validateCaptainRegistration(input)
        return if (errors.isEmpty()) {
            AppResult.Failure(AppError.NetworkRequired)
        } else {
            AppResult.Failure(AppError.Validation(errors))
        }
    }

    override suspend fun login(email: String, password: String): AppResult<Unit> {
        val errors = AuthValidator.validateLogin(email.trim(), password)
        return if (errors.isEmpty()) {
            AppResult.Failure(AppError.NetworkRequired)
        } else {
            AppResult.Failure(AppError.Validation(errors))
        }
    }

    override suspend fun logout(): AppResult<Unit> {
        _profile.value = null
        _session.value = SessionState.Unauthenticated
        return AppResult.Success(Unit)
    }

    override suspend fun updateProfile(input: ProfileUpdateInput): AppResult<UserProfile> =
        AppResult.Failure(AppError.AuthenticationRequired)

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit> = AppResult.Failure(AppError.AuthenticationRequired)

    override suspend fun deleteAccount(input: DeleteAccountInput): AppResult<Unit> =
        AppResult.Failure(AppError.AuthenticationRequired)
}
