package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.data.local.dao.BusinessDao
import com.lebgaa.catchlog.data.local.dao.ProfileDao
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseAuthRepositoryTest {

    private class FakeProfileDao : ProfileDao {
        val items = mutableMapOf<String, ProfileEntity>()
        private val flows = mutableMapOf<String, MutableStateFlow<ProfileEntity?>>()
        override fun observeById(profileId: String): Flow<ProfileEntity?> =
            flows.getOrPut(profileId) { MutableStateFlow(items[profileId]) }

        override suspend fun getById(profileId: String): ProfileEntity? = items[profileId]

        override suspend fun upsert(profile: ProfileEntity) {
            items[profile.id] = profile
            flows.getOrPut(profile.id) { MutableStateFlow(null) }.value = profile
        }

        override suspend fun clear() {
            items.clear()
            flows.values.forEach { it.value = null }
        }
    }

    private class FakeBusinessDao : BusinessDao {
        val items = mutableMapOf<String, BusinessEntity>()
        override fun observeById(businessId: String): Flow<BusinessEntity?> =
            MutableStateFlow(items[businessId])

        override suspend fun getById(businessId: String): BusinessEntity? = items[businessId]

        override suspend fun upsert(business: BusinessEntity) {
            items[business.id] = business
        }

        override suspend fun clear() {
            items.clear()
        }
    }

    private class FakeAuthGateway(
        initial: AuthSessionSnapshot = AuthSessionSnapshot.SignedOut,
    ) : AuthGateway {
        val session = MutableStateFlow(initial)
        var signUpResult: AppResult<AuthSignUpOutcome> =
            AppResult.Success(AuthSignUpOutcome.SignedIn(SignedInUser("user-1", "user@example.test")))
        var signInResult: AppResult<SignedInUser> =
            AppResult.Success(SignedInUser("user-1", "user@example.test"))
        var ownerResult: AppResult<RemoteAccount> = AppResult.Failure(AppError.Unexpected)
        var captainResult: AppResult<RemoteAccount> = AppResult.Failure(AppError.Unexpected)
        var fetchResult: AppResult<RemoteAccount?> = AppResult.Success(null)
        var updateProfileResult: AppResult<RemoteProfile?> = AppResult.Failure(AppError.Unexpected)
        var passwordResult: AppResult<Unit> = AppResult.Success(Unit)
        var signInCalls = 0
        var signUpCalls = 0
        var ownerCalls = 0
        var captainCalls = 0
        var fetchCalls = 0
        var signOutCalls = 0
        var updateProfileCalls = 0
        var lastOwnerArgs: Triple<String, String, String>? = null
        var lastCaptainArgs: Pair<String, String>? = null

        override fun observeSession(): Flow<AuthSessionSnapshot> = session

        override suspend fun signUpEmail(email: String, password: String): AppResult<AuthSignUpOutcome> {
            signUpCalls += 1
            return signUpResult
        }

        override suspend fun signInEmail(email: String, password: String): AppResult<SignedInUser> {
            signInCalls += 1
            return signInResult
        }

        override suspend fun registerOwner(
            fullName: String,
            businessName: String,
            currencyCode: String,
        ): AppResult<RemoteAccount> {
            ownerCalls += 1
            lastOwnerArgs = Triple(fullName, businessName, currencyCode)
            return ownerResult
        }

        override suspend fun registerCaptain(fullName: String, inviteCode: String): AppResult<RemoteAccount> {
            captainCalls += 1
            lastCaptainArgs = fullName to inviteCode
            return captainResult
        }

        override suspend fun fetchAccount(userId: String): AppResult<RemoteAccount?> {
            fetchCalls += 1
            return fetchResult
        }

        override suspend fun updateProfile(
            userId: String,
            fullName: String,
            phone: String?,
        ): AppResult<RemoteProfile?> {
            updateProfileCalls += 1
            return updateProfileResult
        }

        override suspend fun updatePassword(
            email: String,
            currentPassword: String,
            newPassword: String,
        ): AppResult<Unit> = passwordResult

        override suspend fun signOutLocal() {
            signOutCalls += 1
            session.value = AuthSessionSnapshot.SignedOut
        }
    }

    private fun remoteAccount(role: UserRole = UserRole.OWNER, businessId: String? = "biz-1") =
        RemoteAccount(
            profile = RemoteProfile(
                id = "user-1",
                fullName = "User One",
                phone = null,
                businessId = businessId,
                role = role.name,
                createdAt = "2026-12-20T09:00:00Z",
                updatedAt = "2026-12-20T09:05:00Z",
            ),
            business = businessId?.let {
                RemoteBusiness(
                    id = it,
                    ownerId = "user-1",
                    name = "Business One",
                    currencyCode = "DZD",
                    createdAt = "2026-12-20T09:00:00Z",
                    updatedAt = "2026-12-20T09:05:00Z",
                )
            },
        )

    private fun newRepository(
        gateway: FakeAuthGateway,
        profileDao: FakeProfileDao = FakeProfileDao(),
        businessDao: FakeBusinessDao = FakeBusinessDao(),
    ): SupabaseAuthRepository = SupabaseAuthRepository(
        gateway = gateway,
        profileDao = profileDao,
        businessDao = businessDao,
        clock = { 1_000L },
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun loginValidatesBeforeCallingBackend() = runBlocking {
        val gateway = FakeAuthGateway()
        val repository = newRepository(gateway)

        val result = repository.login("bad-email", "")

        assertTrue(result is AppResult.Failure)
        val error = (result as AppResult.Failure).error as AppError.Validation
        assertEquals(setOf("email", "password"), error.fieldErrors.map { it.field }.toSet())
        assertEquals(0, gateway.signInCalls)
    }

    @Test
    fun loginCachesProfileAndBusinessAndSetsSession() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.fetchResult = AppResult.Success(remoteAccount())
        val profileDao = FakeProfileDao()
        val businessDao = FakeBusinessDao()
        val repository = newRepository(gateway, profileDao, businessDao)

        val result = repository.login("user@example.test", "password1")

        assertTrue(result is AppResult.Success)
        val session = repository.observeSession().first()
        assertEquals(SessionState.Authenticated("user-1", "user@example.test"), session)
        val profile = repository.observeProfile().first()
        assertNotNull(profile)
        assertEquals(UserRole.OWNER, profile?.role)
        assertEquals("biz-1", profile?.businessId)
        assertEquals(SyncState.CLEAN, profileDao.items["user-1"]?.syncState)
        assertEquals("DZD", businessDao.items["biz-1"]?.currencyCode)
    }

    @Test
    fun loginMapsInvalidCredentialsAndStaysSignedOut() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.signInResult = AppResult.Failure(AppError.InvalidCredentials)
        val repository = newRepository(gateway)

        val result = repository.login("user@example.test", "password1")

        assertEquals(AppError.InvalidCredentials, (result as AppResult.Failure).error)
        assertEquals(SessionState.Unauthenticated, repository.observeSession().first())
        assertNull(repository.observeProfile().first())
        assertEquals(1, gateway.signInCalls)
    }

    @Test
    fun registerOwnerUsesRpcResponseAndPersistsSession() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.ownerResult = AppResult.Success(remoteAccount())
        val profileDao = FakeProfileDao()
        val businessDao = FakeBusinessDao()
        val repository = newRepository(gateway, profileDao, businessDao)

        val result = repository.registerOwner(
            OwnerRegistrationInput(
                fullName = "  User One ",
                email = " user@example.test ",
                password = "password1",
                businessName = " Business One ",
                currencyCode = "dzd",
            ),
        )

        assertTrue(result is AppResult.Success)
        assertEquals(Triple("User One", "Business One", "DZD"), gateway.lastOwnerArgs)
        assertEquals(SessionState.Authenticated("user-1", "user@example.test"), repository.observeSession().first())
        assertEquals("User One", repository.observeProfile().first()?.fullName)
        assertEquals("DZD", businessDao.items["biz-1"]?.currencyCode)
        assertEquals("User One", profileDao.items["user-1"]?.fullName)
    }

    @Test
    fun registerOwnerWithEmailConfirmationDoesNotClaimSessionOrCallRpc() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.signUpResult = AppResult.Success(
            AuthSignUpOutcome.ConfirmationRequired("user@example.test"),
        )
        val repository = newRepository(gateway)

        val result = repository.registerOwner(
            OwnerRegistrationInput(
                fullName = "User One",
                email = "user@example.test",
                password = "password1",
                businessName = "Business One",
                currencyCode = "DZD",
            ),
        )

        assertTrue(result is AppResult.Success)
        assertEquals(0, gateway.ownerCalls)
        assertEquals(SessionState.Unauthenticated, repository.observeSession().first())
        assertNull(repository.observeProfile().first())
    }

    @Test
    fun registerCaptainSignsOutWhenInviteConsumptionFails() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.captainResult = AppResult.Failure(
            AppError.Validation(listOf(FieldError("inviteCode", ValidationCode.INVALID_INVITE))),
        )
        val repository = newRepository(gateway)

        val result = repository.registerCaptain(
            CaptainRegistrationInput(
                fullName = "Captain One",
                email = "captain@example.test",
                password = "password1",
                inviteCode = "  cl-bad ",
            ),
        )

        assertEquals(
            AppError.Validation(listOf(FieldError("inviteCode", ValidationCode.INVALID_INVITE))),
            (result as AppResult.Failure).error,
        )
        assertEquals("Captain One" to "CL-BAD", gateway.lastCaptainArgs)
        assertEquals(1, gateway.signOutCalls)
        assertEquals(SessionState.Unauthenticated, repository.observeSession().first())
    }

    @Test
    fun cachedSessionRestoresOfflineAndIgnoresRefreshFailure() = runBlocking {
        val profileDao = FakeProfileDao()
        profileDao.upsert(
            ProfileEntity(
                id = "user-1",
                fullName = "Cached Owner",
                phone = null,
                businessId = "biz-1",
                role = UserRole.OWNER,
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 2L,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ),
        )
        val gateway = FakeAuthGateway(AuthSessionSnapshot.SignedIn("user-1", "owner@example.test"))
        gateway.fetchResult = AppResult.Failure(AppError.NetworkRequired)
        val repository = newRepository(gateway, profileDao)

        val session = repository.observeSession().first()
        assertEquals(SessionState.Authenticated("user-1", "owner@example.test"), session)
        assertEquals("Cached Owner", repository.observeProfile().first()?.fullName)
    }

    @Test
    fun authenticatedUserWithoutProfileCanCompleteBusinessSetupWithoutSigningUpAgain() = runBlocking {
        val gateway = FakeAuthGateway(AuthSessionSnapshot.SignedIn("user-1", "user@example.test"))
        gateway.fetchResult = AppResult.Success(null)
        gateway.ownerResult = AppResult.Success(remoteAccount())
        val repository = newRepository(gateway)
        assertEquals(
            SessionState.Authenticated("user-1", "user@example.test"),
            repository.observeSession().first(),
        )
        assertNull(repository.observeProfile().first())

        val result = repository.registerOwner(
            OwnerRegistrationInput(
                fullName = "Owner One",
                email = "user@example.test",
                password = "password1",
                businessName = "Business One",
                currencyCode = "DZD",
            ),
        )

        assertTrue(result is AppResult.Success)
        assertEquals(0, gateway.signUpCalls)
        assertEquals(1, gateway.ownerCalls)
        assertEquals("User One", repository.observeProfile().first()?.fullName)
        assertEquals(SessionState.Authenticated("user-1", "user@example.test"), repository.observeSession().first())
    }

    @Test
    fun updateProfileFailureKeepsCachedProfileUnchanged() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.fetchResult = AppResult.Success(remoteAccount())
        val profileDao = FakeProfileDao()
        val repository = newRepository(gateway, profileDao)
        repository.login("user@example.test", "password1")
        gateway.updateProfileResult = AppResult.Failure(AppError.NetworkRequired)

        val result = repository.updateProfile(
            com.lebgaa.catchlog.domain.model.ProfileUpdateInput("New Name", null),
        )

        assertEquals(AppError.NetworkRequired, (result as AppResult.Failure).error)
        assertEquals("User One", repository.observeProfile().first()?.fullName)
        assertEquals("User One", profileDao.items["user-1"]?.fullName)
    }

    @Test
    fun logoutClearsSessionButPreservesCachedAndPendingLocalRows() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.fetchResult = AppResult.Success(remoteAccount())
        val profileDao = FakeProfileDao()
        val businessDao = FakeBusinessDao()
        val repository = newRepository(gateway, profileDao, businessDao)
        repository.login("user@example.test", "password1")

        val logoutResult = repository.logout()

        assertTrue(logoutResult is AppResult.Success)
        assertEquals(SessionState.Unauthenticated, repository.observeSession().first())
        assertNull(repository.observeProfile().first())
        assertNotNull(profileDao.items["user-1"])
        assertNotNull(businessDao.items["biz-1"])
        assertFalse(profileDao.items.isEmpty())
    }

    @Test
    fun updateProfileValidatesSessionAndMarksLocalRowPending() = runBlocking {
        val gateway = FakeAuthGateway()
        gateway.fetchResult = AppResult.Success(remoteAccount())
        val profileDao = FakeProfileDao()
        val repository = newRepository(gateway, profileDao)

        val unauthenticated = repository.updateProfile(
            com.lebgaa.catchlog.domain.model.ProfileUpdateInput("Name", null),
        )
        assertEquals(AppError.AuthenticationRequired, (unauthenticated as AppResult.Failure).error)

        repository.login("user@example.test", "password1")
        gateway.updateProfileResult = AppResult.Success(
            RemoteProfile(
                id = "user-1",
                fullName = "Updated Name",
                phone = null,
                businessId = "biz-1",
                role = "OWNER",
                createdAt = "2026-12-20T09:00:00Z",
                updatedAt = "2026-12-20T10:00:00Z",
            ),
        )
        val updated = repository.updateProfile(
            com.lebgaa.catchlog.domain.model.ProfileUpdateInput(" Updated Name ", " "),
        )

        val profile = (updated as AppResult.Success).value
        assertEquals("Updated Name", profile.fullName)
        assertNull(profile.phone)
        assertEquals(SyncState.CLEAN, profile.syncState)
        assertEquals(SyncState.CLEAN, profileDao.items["user-1"]?.syncState)
        assertEquals(1, gateway.updateProfileCalls)
    }
}
