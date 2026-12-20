package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.data.account.AccountDataCleaner
import com.lebgaa.catchlog.data.account.AccountDeletionGateway
import com.lebgaa.catchlog.data.local.dao.BusinessDao
import com.lebgaa.catchlog.data.local.dao.ProfileDao
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.domain.model.DeleteAccountInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseAuthRepositoryDeleteTest {
    private class MemoryProfileDao : ProfileDao {
        val items = mutableMapOf<String, ProfileEntity>()
        override fun observeById(profileId: String): Flow<ProfileEntity?> =
            MutableStateFlow(items[profileId])
        override suspend fun getById(profileId: String): ProfileEntity? = items[profileId]
        override suspend fun upsert(profile: ProfileEntity) { items[profile.id] = profile }
        override suspend fun clear() { items.clear() }
    }

    private class MemoryBusinessDao : BusinessDao {
        val items = mutableMapOf<String, BusinessEntity>()
        override fun observeById(businessId: String): Flow<BusinessEntity?> =
            MutableStateFlow(items[businessId])
        override suspend fun getById(businessId: String): BusinessEntity? = items[businessId]
        override suspend fun upsert(business: BusinessEntity) { items[business.id] = business }
        override suspend fun clear() { items.clear() }
    }

    private class TestGateway : AuthGateway {
        val session = MutableStateFlow<AuthSessionSnapshot>(
            AuthSessionSnapshot.SignedIn("user-1", "owner@example.test"),
        )
        var signOutCalls = 0
        override fun observeSession(): Flow<AuthSessionSnapshot> = session
        override suspend fun signUpEmail(email: String, password: String): AppResult<AuthSignUpOutcome> =
            AppResult.Failure(AppError.Unexpected)
        override suspend fun signInEmail(email: String, password: String): AppResult<SignedInUser> =
            AppResult.Failure(AppError.Unexpected)
        override suspend fun registerOwner(fullName: String, businessName: String, currencyCode: String): AppResult<RemoteAccount> =
            AppResult.Failure(AppError.Unexpected)
        override suspend fun registerCaptain(fullName: String, inviteCode: String): AppResult<RemoteAccount> =
            AppResult.Failure(AppError.Unexpected)
        override suspend fun fetchAccount(userId: String): AppResult<RemoteAccount?> = AppResult.Success(null)
        override suspend fun updateProfile(userId: String, fullName: String, phone: String?): AppResult<RemoteProfile?> =
            AppResult.Failure(AppError.Unexpected)
        override suspend fun updatePassword(email: String, currentPassword: String, newPassword: String): AppResult<Unit> =
            AppResult.Failure(AppError.Unexpected)
        override suspend fun signOutLocal() { signOutCalls += 1 }
    }

    private class TestDeletionGateway : AccountDeletionGateway {
        var result: AppResult<Unit> = AppResult.Success(Unit)
        var calls = 0
        override suspend fun deleteAccount(): AppResult<Unit> {
            calls += 1
            return result
        }
    }

    private class RecordingCleaner : AccountDataCleaner {
        val cleared = mutableListOf<String>()
        override suspend fun clearAccount(userId: String) { cleared += userId }
    }

    private fun seedProfile(dao: MemoryProfileDao) {
        dao.items["user-1"] = ProfileEntity(
            id = "user-1",
            fullName = "Owner One",
            phone = null,
            businessId = "business-1",
            role = UserRole.OWNER,
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastError = null,
        )
    }

    private fun ProfileEntity(
        id: String,
        fullName: String,
        phone: String?,
        businessId: String?,
        role: UserRole?,
        createdAt: Long,
        localUpdatedAt: Long,
        remoteUpdatedAt: Long?,
        syncState: SyncState,
        lastError: com.lebgaa.catchlog.domain.model.SyncErrorCode?,
    ) = com.lebgaa.catchlog.data.local.entity.ProfileEntity(
        id = id,
        fullName = fullName,
        phone = phone,
        businessId = businessId,
        role = role,
        createdAt = createdAt,
        localUpdatedAt = localUpdatedAt,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = lastError,
    )

    @Test
    fun confirmedServerDeletionClearsLocalAccountAndSession() = runBlocking {
        val profileDao = MemoryProfileDao().also(::seedProfile)
        val gateway = TestGateway()
        val deletion = TestDeletionGateway()
        val cleaner = RecordingCleaner()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val repo = SupabaseAuthRepository(
                gateway = gateway,
                profileDao = profileDao,
                businessDao = MemoryBusinessDao(),
                scope = scope,
                accountDeletionGateway = deletion,
                accountDataCleaner = cleaner,
            )
            repo.observeSession().first { it is SessionState.Authenticated }

            val result = repo.deleteAccount(DeleteAccountInput("owner@example.test"))
            assertTrue(result is AppResult.Success)
            assertEquals(1, deletion.calls)
            assertEquals(listOf("user-1"), cleaner.cleared)
            assertEquals(1, gateway.signOutCalls)
            assertTrue(repo.observeSession().first() is SessionState.Unauthenticated)
            assertNull(repo.observeProfile().first())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun mismatchedEmailAndServerFailureLeaveLocalStateAndSessionIntact() = runBlocking {
        val profileDao = MemoryProfileDao().also(::seedProfile)
        val gateway = TestGateway()
        val deletion = TestDeletionGateway()
        val cleaner = RecordingCleaner()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val repo = SupabaseAuthRepository(
                gateway = gateway,
                profileDao = profileDao,
                businessDao = MemoryBusinessDao(),
                scope = scope,
                accountDeletionGateway = deletion,
                accountDataCleaner = cleaner,
            )
            repo.observeSession().first { it is SessionState.Authenticated }

            val mismatch = repo.deleteAccount(DeleteAccountInput("wrong@example.test"))
            assertEquals(
                AppResult.Failure(
                    AppError.Validation(
                        listOf(FieldError("confirmationEmail", ValidationCode.INVALID_FORMAT)),
                    ),
                ),
                mismatch,
            )
            assertEquals(0, deletion.calls)

            deletion.result = AppResult.Failure(AppError.PermissionDenied)
            val blocked = repo.deleteAccount(DeleteAccountInput("owner@example.test"))
            assertEquals(AppResult.Failure(AppError.PermissionDenied), blocked)
            assertEquals(1, deletion.calls)
            assertTrue(cleaner.cleared.isEmpty())
            assertEquals(0, gateway.signOutCalls)
            assertTrue(repo.observeSession().first() is SessionState.Authenticated)
            assertTrue(repo.observeProfile().first() != null)
        } finally {
            scope.cancel()
        }
    }
}
