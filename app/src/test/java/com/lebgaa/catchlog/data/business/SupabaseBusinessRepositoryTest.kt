package com.lebgaa.catchlog.data.business

import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.local.dao.BusinessDao
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CaptainInvite
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseBusinessRepositoryTest {

    private class FakeBusinessDao : BusinessDao {
        val items = mutableMapOf<String, BusinessEntity>()
        val flows = mutableMapOf<String, MutableStateFlow<BusinessEntity?>>()

        override fun observeById(businessId: String): Flow<BusinessEntity?> =
            flows.getOrPut(businessId) { MutableStateFlow(items[businessId]) }

        override suspend fun getById(businessId: String): BusinessEntity? = items[businessId]

        override suspend fun upsert(business: BusinessEntity) {
            items[business.id] = business
            flows.getOrPut(business.id) { MutableStateFlow(null) }.value = business
        }

        override suspend fun clear() {
            items.clear()
            flows.values.forEach { it.value = null }
        }
    }

    private class FakeInviteGateway(
        var result: AppResult<CaptainInvite> = AppResult.Failure(AppError.Unexpected),
    ) : InviteGateway {
        var calls = 0
        override suspend fun createCaptainInvite(): AppResult<CaptainInvite> {
            calls += 1
            return result
        }
    }

    private fun storeFor(role: UserRole?, authenticated: Boolean = true): FakeCatchLogStore {
        val userId = "user-1"
        val profile = if (role == null) null else UserProfile(
            id = userId,
            fullName = "User One",
            phone = null,
            businessId = "business-1",
            role = role,
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        val business = Business(
            id = "business-1",
            ownerId = "owner-1",
            name = "Business One",
            currencyCode = "DZD",
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        return FakeCatchLogStore(
            initialSession = if (authenticated) {
                SessionState.Authenticated(userId, "user@example.test")
            } else {
                SessionState.Unauthenticated
            },
            initialProfile = profile,
            initialBusiness = business,
        )
    }

    @Test
    fun ownerCreatesInviteAndObservesCachedBusiness() = runBlocking {
        val store = storeFor(UserRole.OWNER)
        val businessDao = FakeBusinessDao()
        businessDao.upsert(
            BusinessEntity(
                id = "business-1",
                ownerId = "owner-1",
                name = "Business One",
                currencyCode = "DZD",
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 1L,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ),
        )
        val invite = CaptainInvite(
            id = "invite-1",
            businessId = "business-1",
            code = "CL-ABC123",
            expiresAt = 10_000L,
            usedAt = null,
            usedBy = null,
        )
        val gateway = FakeInviteGateway(AppResult.Success(invite))
        val repository = SupabaseBusinessRepository(FakeAuthRepository(store), businessDao, gateway)

        assertEquals("Business One", repository.observeBusiness().first()?.name)
        assertEquals(AppResult.Success(invite), repository.createCaptainInvite())
        assertEquals(1, gateway.calls)
    }

    @Test
    fun captainAndUnauthenticatedCallersCannotCreateInvite() = runBlocking {
        val captainGateway = FakeInviteGateway()
        val captainRepository = SupabaseBusinessRepository(
            FakeAuthRepository(storeFor(UserRole.CAPTAIN)),
            FakeBusinessDao(),
            captainGateway,
        )
        assertEquals(
            AppError.PermissionDenied,
            (captainRepository.createCaptainInvite() as AppResult.Failure).error,
        )
        assertEquals(0, captainGateway.calls)

        val anonGateway = FakeInviteGateway()
        val anonRepository = SupabaseBusinessRepository(
            FakeAuthRepository(storeFor(null, authenticated = false)),
            FakeBusinessDao(),
            anonGateway,
        )
        assertEquals(
            AppError.AuthenticationRequired,
            (anonRepository.createCaptainInvite() as AppResult.Failure).error,
        )
        assertEquals(0, anonGateway.calls)
    }

    @Test
    fun mismatchedInviteBusinessIsRejectedAsUnexpected() = runBlocking {
        val gateway = FakeInviteGateway(
            AppResult.Success(
                CaptainInvite("invite-1", "other-business", "CL-ABC123", 10_000L, null, null),
            ),
        )
        val repository = SupabaseBusinessRepository(
            FakeAuthRepository(storeFor(UserRole.OWNER)),
            FakeBusinessDao(),
            gateway,
        )
        assertEquals(
            AppError.Unexpected,
            (repository.createCaptainInvite() as AppResult.Failure).error,
        )
    }

    @Test
    fun offlineFailureIsPropagatedAndBusinessHiddenWhenSignedOut() = runBlocking {
        val store = storeFor(UserRole.OWNER)
        val gateway = FakeInviteGateway(AppResult.Failure(AppError.NetworkRequired))
        val repository = SupabaseBusinessRepository(FakeAuthRepository(store), FakeBusinessDao(), gateway)

        assertEquals(
            AppError.NetworkRequired,
            (repository.createCaptainInvite() as AppResult.Failure).error,
        )
        store.session.value = SessionState.Unauthenticated
        assertNull(repository.observeBusiness().first())
    }
}
