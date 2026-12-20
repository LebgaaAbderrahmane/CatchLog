package com.lebgaa.catchlog.ui.profile

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.sync.MutableConnectivityMonitor
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteAccountViewModelTest {
    private class PendingRepository(initial: Int = 0) : PendingChangesRepository {
        val count = MutableStateFlow(initial)
        override fun observePendingCount(): Flow<Int> = count
    }

    private fun store(role: UserRole = UserRole.OWNER): FakeCatchLogStore {
        val userId = if (role == UserRole.OWNER) "owner-1" else "captain-1"
        val profile = UserProfile(
            id = userId,
            fullName = if (role == UserRole.OWNER) "Owner One" else "Captain One",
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
            initialSession = SessionState.Authenticated(userId, "$userId@example.test"),
            initialProfile = profile,
            initialBusiness = business,
        )
    }

    private fun viewModel(
        fakeStore: FakeCatchLogStore,
        pendingCount: Int = 0,
        monitor: MutableConnectivityMonitor = MutableConnectivityMonitor(true),
        scope: CoroutineScope,
    ) = DeleteAccountViewModel(
        authRepository = FakeAuthRepository(fakeStore),
        businessRepository = FakeBusinessRepository(fakeStore),
        pendingChangesRepository = PendingRepository(pendingCount),
        connectivityMonitor = monitor,
        workScope = scope,
    )

    @Test
    fun ownerDeletionRequiresMatchingEmailAndClearsLocalState() = runBlocking {
        val fakeStore = store(UserRole.OWNER)
        val monitor = MutableConnectivityMonitor(true)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(fakeStore, pendingCount = 2, monitor = monitor, scope = scope)
            waitUntil {
                vm.state.value.email == "owner-1@example.test" &&
                    vm.state.value.businessName == "Business One" &&
                    vm.state.value.pendingCount == 2
            }

            vm.deleteAccount()
            assertEquals(R.string.delete_account_confirmation_required, vm.state.value.emailErrorRes)

            vm.onConfirmationEmailChanged("wrong@example.test")
            assertNull(vm.state.value.emailErrorRes)
            vm.deleteAccount()
            assertEquals(R.string.delete_account_email_mismatch, vm.state.value.emailErrorRes)
            assertTrue(fakeStore.session.value is SessionState.Authenticated)

            vm.onConfirmationEmailChanged("OWNER-1@example.test")
            vm.deleteAccount()
            waitUntil { fakeStore.session.value is SessionState.Unauthenticated }
            assertFalse(vm.state.value.isDeleting)
            assertNull(vm.state.value.errorRes)
            assertNull(fakeStore.profile.value)
            assertNull(fakeStore.business.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun captainWithOpenTripGetsSafeBlockedMessageAndKeepsData() = runBlocking {
        val fakeStore = store(UserRole.CAPTAIN)
        fakeStore.trips.value = listOf(
            Trip(
                id = "t1",
                businessId = "business-1",
                tripReference = "TR-20261220-ABC123",
                vesselId = "v1",
                captainId = "captain-1",
                captainNameSnapshot = "Captain One",
                status = TripStatus.DRAFT,
                departureAt = 1_000L,
                returnAt = null,
                generalArea = null,
                notes = null,
                submittedAt = null,
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 1L,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                deletedAt = null,
            ),
        )
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(fakeStore, scope = scope)
            vm.onConfirmationEmailChanged("captain-1@example.test")
            vm.deleteAccount()
            waitUntil { vm.state.value.errorRes != null }
            assertEquals(R.string.delete_account_blocked_open_trips, vm.state.value.errorRes)
            assertTrue(fakeStore.session.value is SessionState.Authenticated)
            assertEquals(1, fakeStore.trips.value.size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun offlineDeletionDoesNotCallRepository() = runBlocking {
        val fakeStore = store(UserRole.OWNER)
        val monitor = MutableConnectivityMonitor(false)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(fakeStore, monitor = monitor, scope = scope)
            waitUntil { !vm.state.value.isOnline && vm.state.value.email == "owner-1@example.test" }
            vm.onConfirmationEmailChanged("owner-1@example.test")
            vm.deleteAccount()
            assertEquals(R.string.delete_account_offline_error, vm.state.value.errorRes)
            assertTrue(fakeStore.session.value is SessionState.Authenticated)
            assertTrue(fakeStore.profile.value != null)
        } finally {
            scope.cancel()
        }
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(3_000L) {
            while (!condition()) delay(10L)
        }
    }
}
