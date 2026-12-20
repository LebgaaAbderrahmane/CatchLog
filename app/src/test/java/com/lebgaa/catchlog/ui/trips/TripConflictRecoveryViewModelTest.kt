package com.lebgaa.catchlog.ui.trips

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeReportRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.data.fake.StubSyncRepository
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripConflictRecoveryViewModelTest {

    private fun store(
        role: UserRole = UserRole.CAPTAIN,
        tripStatus: TripStatus = TripStatus.DRAFT,
    ): FakeCatchLogStore {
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
        val vessel = Vessel(
            id = "v1",
            businessId = "business-1",
            name = "Amira",
            registrationNumber = null,
            notes = null,
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            deletedAt = null,
        )
        val trip = Trip(
            id = "t1",
            businessId = "business-1",
            tripReference = "TR-20261220-ABC123",
            vesselId = "v1",
            captainId = "captain-1",
            captainNameSnapshot = "Captain One",
            status = tripStatus,
            departureAt = 1_000L,
            returnAt = null,
            generalArea = null,
            notes = "Local edit",
            submittedAt = if (tripStatus == TripStatus.SUBMITTED) 2_000L else null,
            createdAt = 1L,
            localUpdatedAt = 50_000L,
            remoteUpdatedAt = 10_000L,
            syncState = SyncState.CONFLICT,
            lastSyncError = com.lebgaa.catchlog.domain.model.SyncErrorCode.CONFLICT,
            deletedAt = null,
        )
        return FakeCatchLogStore(
            initialSession = SessionState.Authenticated(userId, "$userId@example.test"),
            initialProfile = profile,
            initialBusiness = business,
            initialVessels = listOf(vessel),
            initialTrips = listOf(trip),
        )
    }

    private fun viewModel(
        fakeStore: FakeCatchLogStore,
        sync: StubSyncRepository,
        scope: CoroutineScope,
    ) = TripDetailViewModel(
        tripRepository = FakeTripRepository(fakeStore),
        vesselRepository = FakeVesselRepository(fakeStore),
        reportRepository = FakeReportRepository(fakeStore),
        membershipProvider = AuthMembershipProvider(FakeAuthRepository(fakeStore)),
        tripId = "t1",
        workScope = scope,
        syncRepository = sync,
    )

    @Test
    fun keepLocalResolvesConflictThroughSyncRepositoryAndEmitsEvent() = runBlocking {
        val fakeStore = store()
        val sync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(fakeStore, sync, scope)
            val conflictState = vm.state.first { !it.isLoading && it.hasConflict }
            assertTrue(conflictState.canKeepLocalConflict)
            assertTrue(conflictState.canUseServerConflict)

            sync.onResolveConflict = { _, _ ->
                sync.status.value = sync.status.value.copy(conflictTripIds = emptySet())
                AppResult.Success(Unit)
            }
            vm.keepLocalConflict()
            val event = vm.events.first()
            assertEquals(TripDetailEvent.ConflictResolved(ConflictResolution.KEEP_LOCAL), event)
            assertEquals(1, sync.resolveCalls)
            assertEquals("t1", sync.lastResolvedTripId)
            assertEquals(ConflictResolution.KEEP_LOCAL, sync.lastResolution)
            val after = vm.state.first { !it.hasConflict }
            assertFalse(after.isResolvingConflict)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun useServerSuccessEmitsServerResolutionEvent() = runBlocking {
        val fakeStore = store()
        val sync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(fakeStore, sync, scope)
            vm.state.first { !it.isLoading && it.hasConflict }
            sync.onResolveConflict = { _, _ ->
                sync.status.value = sync.status.value.copy(conflictTripIds = emptySet())
                AppResult.Success(Unit)
            }
            vm.useServerConflict()
            assertEquals(
                TripDetailEvent.ConflictResolved(ConflictResolution.USE_SERVER),
                vm.events.first(),
            )
            assertEquals(ConflictResolution.USE_SERVER, sync.lastResolution)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun keepLocalFailureShowsSafeExplanationAndKeepsConflictVisible() = runBlocking {
        val fakeStore = store()
        val sync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(fakeStore, sync, scope)
            vm.state.first { !it.isLoading && it.hasConflict }
            sync.onResolveConflict = { _, _ ->
                AppResult.Failure(
                    AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_TRIP),
                )
            }
            vm.keepLocalConflict()
            val failed = vm.state.first { !it.isResolvingConflict && it.conflictErrorRes != null }
            assertEquals(R.string.trip_conflict_keep_local_blocked, failed.conflictErrorRes)
            assertTrue(failed.hasConflict)
            assertEquals(1, sync.resolveCalls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun ownerAndSubmittedTripCannotKeepLocalFromUi() = runBlocking {
        val ownerStore = store(role = UserRole.OWNER)
        val ownerSync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        val ownerScope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(ownerStore, ownerSync, ownerScope)
            val state = vm.state.first { !it.isLoading && it.hasConflict }
            assertFalse(state.canKeepLocalConflict)
            assertFalse(state.canUseServerConflict)
            vm.keepLocalConflict()
            val failed = vm.state.first { it.conflictErrorRes != null }
            assertEquals(R.string.trip_conflict_error_permission, failed.conflictErrorRes)
            assertEquals(0, ownerSync.resolveCalls)
        } finally {
            ownerScope.cancel()
        }

        val submittedStore = store(tripStatus = TripStatus.SUBMITTED)
        val submittedSync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        val submittedScope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = viewModel(submittedStore, submittedSync, submittedScope)
            val state = vm.state.first { !it.isLoading && it.hasConflict }
            assertFalse(state.canKeepLocalConflict)
            assertTrue(state.canUseServerConflict)
            vm.keepLocalConflict()
            val failed = vm.state.first { it.conflictErrorRes != null }
            assertEquals(
                R.string.trip_conflict_keep_local_blocked_submitted,
                failed.conflictErrorRes,
            )
            assertEquals(0, submittedSync.resolveCalls)
        } finally {
            submittedScope.cancel()
        }
    }
}
