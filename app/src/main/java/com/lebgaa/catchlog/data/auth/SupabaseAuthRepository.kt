package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.data.account.AccountDataCleaner
import com.lebgaa.catchlog.data.account.AccountDeletionGateway
import com.lebgaa.catchlog.data.account.NoOpAccountDataCleaner
import com.lebgaa.catchlog.data.account.UnconfiguredAccountDeletionGateway
import com.lebgaa.catchlog.data.local.dao.BusinessDao
import com.lebgaa.catchlog.data.local.dao.ProfileDao
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.data.local.toEntity
import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.DeleteAccountInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.model.ProfileUpdateInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.validation.AuthValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SupabaseAuthRepository(
    private val gateway: AuthGateway,
    private val profileDao: ProfileDao,
    private val businessDao: BusinessDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val accountDeletionGateway: AccountDeletionGateway = UnconfiguredAccountDeletionGateway(),
    private val accountDataCleaner: AccountDataCleaner = NoOpAccountDataCleaner,
) : AuthRepository {

    private val _session = MutableStateFlow<SessionState>(SessionState.Loading)
    private val _profile = MutableStateFlow<UserProfile?>(null)

    @Volatile
    private var registrationInProgress = false

    init {
        scope.launch {
            try {
                gateway.observeSession().collect(::handleSessionSnapshot)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _profile.value = null
                _session.value = SessionState.Unauthenticated
            }
        }
    }

    override fun observeSession(): Flow<SessionState> = _session.asStateFlow()

    override fun observeProfile(): Flow<UserProfile?> = _profile.asStateFlow()

    override suspend fun registerOwner(input: OwnerRegistrationInput): AppResult<Unit> {
        val normalized = input.copy(
            fullName = input.fullName.trim(),
            email = input.email.trim(),
            businessName = input.businessName.trim(),
            currencyCode = input.currencyCode.trim().uppercase(),
        )
        val errors = AuthValidator.validateOwnerRegistration(normalized)
        if (errors.isNotEmpty()) return AppResult.Failure(AppError.Validation(errors))
        return registerAccount(
            email = normalized.email,
            password = input.password,
            rpc = {
                gateway.registerOwner(
                    fullName = normalized.fullName,
                    businessName = normalized.businessName,
                    currencyCode = normalized.currencyCode,
                )
            },
        )
    }

    override suspend fun registerCaptain(input: CaptainRegistrationInput): AppResult<Unit> {
        val normalized = input.copy(
            fullName = input.fullName.trim(),
            email = input.email.trim(),
            inviteCode = input.inviteCode.trim().uppercase(),
        )
        val errors = AuthValidator.validateCaptainRegistration(normalized)
        if (errors.isNotEmpty()) return AppResult.Failure(AppError.Validation(errors))
        return registerAccount(
            email = normalized.email,
            password = input.password,
            rpc = {
                gateway.registerCaptain(
                    fullName = normalized.fullName,
                    inviteCode = normalized.inviteCode,
                )
            },
        )
    }

    override suspend fun login(email: String, password: String): AppResult<Unit> {
        val normalizedEmail = email.trim()
        val errors = AuthValidator.validateLogin(normalizedEmail, password)
        if (errors.isNotEmpty()) return AppResult.Failure(AppError.Validation(errors))

        val signedIn = when (val result = gateway.signInEmail(normalizedEmail, password)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }

        when (val accountResult = gateway.fetchAccount(signedIn.userId)) {
            is AppResult.Success -> {
                val account = accountResult.value
                if (account != null) {
                    cacheAccount(account, overwriteDirty = false)
                } else if (_profile.value?.id != signedIn.userId) {
                    _profile.value = loadCachedProfile(signedIn.userId)
                }
            }

            is AppResult.Failure -> {
                if (_profile.value?.id != signedIn.userId) {
                    _profile.value = loadCachedProfile(signedIn.userId)
                }
            }
        }
        _session.value = SessionState.Authenticated(signedIn.userId, signedIn.email)
        return AppResult.Success(Unit)
    }

    override suspend fun logout(): AppResult<Unit> {
        try {
            gateway.signOutLocal()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            // Local in-memory state must clear even if the SDK sign-out call fails.
        }
        _profile.value = null
        _session.value = SessionState.Unauthenticated
        return AppResult.Success(Unit)
    }

    override suspend fun updateProfile(input: ProfileUpdateInput): AppResult<UserProfile> {
        val session = _session.value as? SessionState.Authenticated
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        val errors = AuthValidator.validateProfileUpdate(input)
        if (errors.isNotEmpty()) return AppResult.Failure(AppError.Validation(errors))

        val current = _profile.value?.takeIf { it.id == session.userId }
            ?: return AppResult.Failure(AppError.NotFound)
        val fullName = input.fullName.trim()
        val phone = input.phone?.trim()?.takeIf { it.isNotEmpty() }
        val remote = when (
            val result = gateway.updateProfile(
                userId = session.userId,
                fullName = fullName,
                phone = phone,
            )
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
                ?: return AppResult.Failure(AppError.NotFound)
        }
        val updated = AuthCacheMapper.toProfile(remote, clock())
        profileDao.upsert(updated.toEntity())
        _profile.value = updated
        return AppResult.Success(updated)
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): AppResult<Unit> {
        val session = _session.value as? SessionState.Authenticated
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        val errors = AuthValidator.validatePasswordChange(currentPassword, newPassword)
        if (errors.isNotEmpty()) return AppResult.Failure(AppError.Validation(errors))
        return gateway.updatePassword(
            email = session.email,
            currentPassword = currentPassword,
            newPassword = newPassword,
        )
    }

    override suspend fun deleteAccount(input: DeleteAccountInput): AppResult<Unit> {
        val session = _session.value as? SessionState.Authenticated
            ?: return AppResult.Failure(AppError.AuthenticationRequired)
        if (!input.confirmationEmail.trim().equals(session.email, ignoreCase = true)) {
            return AppResult.Failure(
                AppError.Validation(
                    listOf(
                        com.lebgaa.catchlog.domain.result.FieldError(
                            "confirmationEmail",
                            com.lebgaa.catchlog.domain.result.ValidationCode.INVALID_FORMAT,
                        ),
                    ),
                ),
            )
        }
        return when (val result = accountDeletionGateway.deleteAccount()) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                try {
                    accountDataCleaner.clearAccount(session.userId)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // Session is still cleared below; local cleanup is retried best-effort by OS storage.
                }
                try {
                    gateway.signOutLocal()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // Local in-memory state clears even if SDK sign-out reports an error.
                }
                _profile.value = null
                _session.value = SessionState.Unauthenticated
                AppResult.Success(Unit)
            }
        }
    }

    private suspend fun registerAccount(
        email: String,
        password: String,
        rpc: suspend () -> AppResult<RemoteAccount>,
    ): AppResult<Unit> {
        registrationInProgress = true
        try {
            val existingSession = _session.value as? SessionState.Authenticated
            if (existingSession != null) {
                if (_profile.value?.id == existingSession.userId) {
                    return AppResult.Failure(AppError.PermissionDenied)
                }
                return when (val accountResult = rpc()) {
                    is AppResult.Failure -> accountResult
                    is AppResult.Success -> {
                        val account = accountResult.value
                        cacheAccount(account, overwriteDirty = true)
                        _profile.value = loadCachedProfile(account.profile.id) ?: _profile.value
                        _session.value = SessionState.Authenticated(
                            userId = account.profile.id,
                            email = existingSession.email.ifBlank { email },
                        )
                        AppResult.Success(Unit)
                    }
                }
            }
            val signUpResult = gateway.signUpEmail(email, password)
            val outcome = when (signUpResult) {
                is AppResult.Failure -> return signUpResult
                is AppResult.Success -> signUpResult.value
            }
            if (outcome is AuthSignUpOutcome.ConfirmationRequired) {
                return AppResult.Success(Unit)
            }
            val signedIn = (outcome as AuthSignUpOutcome.SignedIn).user
            return when (val accountResult = rpc()) {
                is AppResult.Failure -> {
                    try {
                        gateway.signOutLocal()
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (_: Exception) {
                        // Best-effort cleanup; the error result is still returned below.
                    }
                    _profile.value = null
                    _session.value = SessionState.Unauthenticated
                    accountResult
                }

                is AppResult.Success -> {
                    val account = accountResult.value
                    cacheAccount(account, overwriteDirty = true)
                    _profile.value = loadCachedProfile(account.profile.id) ?: _profile.value
                    _session.value = SessionState.Authenticated(
                        userId = account.profile.id,
                        email = signedIn.email.ifBlank { email },
                    )
                    AppResult.Success(Unit)
                }
            }
        } finally {
            registrationInProgress = false
        }
    }

    private suspend fun handleSessionSnapshot(snapshot: AuthSessionSnapshot) {
        if (registrationInProgress) return
        when (snapshot) {
            AuthSessionSnapshot.Loading -> {
                if (_session.value !is SessionState.Authenticated) {
                    _session.value = SessionState.Loading
                }
            }

            AuthSessionSnapshot.SignedOut,
            AuthSessionSnapshot.RefreshFailed,
            -> {
                _profile.value = null
                _session.value = SessionState.Unauthenticated
            }

            is AuthSessionSnapshot.SignedIn -> handleSignedIn(snapshot)
        }
    }

    private suspend fun handleSignedIn(snapshot: AuthSessionSnapshot.SignedIn) {
        val currentSession = _session.value
        if (
            currentSession is SessionState.Authenticated &&
            currentSession.userId == snapshot.userId &&
            _profile.value?.id == snapshot.userId
        ) {
            return
        }
        if (
            currentSession is SessionState.Authenticated &&
            currentSession.userId != snapshot.userId
        ) {
            _profile.value = null
        }

        val cached = loadCachedProfile(snapshot.userId)
        if (cached != null) {
            _profile.value = cached
            _session.value = SessionState.Authenticated(snapshot.userId, snapshot.email)
            scope.launch { refreshAccount(snapshot.userId) }
            return
        }

        if (_session.value !is SessionState.Authenticated) {
            _session.value = SessionState.Loading
        }
        when (val accountResult = gateway.fetchAccount(snapshot.userId)) {
            is AppResult.Success -> {
                val account = accountResult.value
                if (account != null) {
                    cacheAccount(account, overwriteDirty = false)
                } else {
                    _profile.value = null
                }
            }

            is AppResult.Failure -> {
                _profile.value = null
            }
        }
        _session.value = SessionState.Authenticated(snapshot.userId, snapshot.email)
    }

    private suspend fun refreshAccount(userId: String) {
        when (val result = gateway.fetchAccount(userId)) {
            is AppResult.Success -> result.value?.let { cacheAccount(it, overwriteDirty = false) }
            is AppResult.Failure -> Unit
        }
    }

    private suspend fun loadCachedProfile(userId: String): UserProfile? =
        profileDao.getById(userId)?.toDomain()

    private suspend fun cacheAccount(
        account: RemoteAccount,
        overwriteDirty: Boolean,
    ) {
        val now = clock()
        val remoteProfile = AuthCacheMapper.toProfile(account.profile, now)
        val existingProfile = profileDao.getById(remoteProfile.id)
        val effectiveProfile = if (
            !overwriteDirty &&
            existingProfile != null &&
            existingProfile.syncState != SyncState.CLEAN
        ) {
            existingProfile.toDomain()
        } else {
            profileDao.upsert(remoteProfile.toEntity())
            remoteProfile
        }
        _profile.value = effectiveProfile

        account.business?.let { remoteBusiness ->
            val mapped = AuthCacheMapper.toBusiness(remoteBusiness, now)
            val existingBusiness = businessDao.getById(mapped.id)
            val keepLocal = !overwriteDirty &&
                existingBusiness != null &&
                existingBusiness.syncState != SyncState.CLEAN
            if (!keepLocal) {
                businessDao.upsert(mapped.toEntity())
            }
        }
    }
}
