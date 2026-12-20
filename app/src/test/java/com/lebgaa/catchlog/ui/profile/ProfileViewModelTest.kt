package com.lebgaa.catchlog.ui.profile

import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileViewModelTest {

    private class FakePendingChangesRepository(initialCount: Int) : PendingChangesRepository {
        val count = MutableStateFlow(initialCount)
        override fun observePendingCount(): Flow<Int> = count
    }

    private fun authenticatedStore(): FakeCatchLogStore {
        val profile = UserProfile(
            id = "owner-1",
            fullName = "Owner One",
            phone = null,
            businessId = "biz-1",
            role = UserRole.OWNER,
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        val business = Business(
            id = "biz-1",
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
            initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
            initialProfile = profile,
            initialBusiness = business,
        )
    }

    @Test
    fun logoutWithPendingChangesRequiresWarningAndPreservesThem() = runBlocking {
        val store = authenticatedStore()
        val pending = FakePendingChangesRepository(3)
        val viewModel = ProfileViewModel(
            authRepository = FakeAuthRepository(store),
            businessRepository = FakeBusinessRepository(store),
            pendingChangesRepository = pending,
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        assertEquals(3, viewModel.state.value.pendingCount)

        viewModel.onLogoutRequested()

        val event = viewModel.events.first()
        assertEquals(ProfileEvent.ShowLogoutWarning(3), event)
        assertTrue(store.session.value is SessionState.Authenticated)
        pending.count.value = 3

        viewModel.onLogoutConfirmed()
        assertEquals(SessionState.Unauthenticated, store.session.value)
        assertNotNull(store.business.value)
    }

    @Test
    fun logoutWithoutPendingChangesCompletesImmediately() = runBlocking {
        val store = authenticatedStore()
        val viewModel = ProfileViewModel(
            authRepository = FakeAuthRepository(store),
            businessRepository = FakeBusinessRepository(store),
            pendingChangesRepository = FakePendingChangesRepository(0),
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )

        viewModel.onLogoutRequested()

        assertEquals(SessionState.Unauthenticated, store.session.value)
    }
}
