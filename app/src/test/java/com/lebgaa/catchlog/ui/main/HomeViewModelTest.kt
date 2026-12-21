package com.lebgaa.catchlog.ui.main

import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeReportRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.data.fake.StubSyncRepository
import com.lebgaa.catchlog.data.sync.MutableConnectivityMonitor
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeViewModelTest {

    private class PendingRepository(initial: Int) : PendingChangesRepository {
        val count = MutableStateFlow(initial)
        override fun observePendingCount(): Flow<Int> = count
    }

    private fun profile(role: UserRole = UserRole.OWNER) = UserProfile(
        id = if (role == UserRole.OWNER) "owner-1" else "captain-1",
        fullName = if (role == UserRole.OWNER) "Owner A" else "Captain A",
        phone = null,
        businessId = "biz-1",
        role = role,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )

    private fun store() = FakeCatchLogStore(
        clock = { 100L },
        initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
        initialProfile = profile(),
        initialBusiness = Business(
            id = "biz-1",
            ownerId = "owner-1",
            name = "Atlantic Fleet",
            currencyCode = "DZD",
            createdAt = 1L,
            localUpdatedAt = 1L,
            remoteUpdatedAt = 1L,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        ),
        initialVessels = listOf(
            Vessel(
                id = "v1", businessId = "biz-1", name = "Amira",
                registrationNumber = null, notes = null, createdAt = 1L,
                localUpdatedAt = 1L, remoteUpdatedAt = 1L,
                syncState = SyncState.CLEAN, lastSyncError = null, deletedAt = null,
            ),
        ),
        initialTrips = listOf(
            Trip(
                id = "t1", businessId = "biz-1", tripReference = "TR-20261220-AAA111",
                vesselId = "v1", captainId = "captain-1", captainNameSnapshot = "Captain A",
                status = TripStatus.ACTIVE, departureAt = 1_000L, returnAt = null,
                generalArea = "North", notes = null, submittedAt = null, createdAt = 1L,
                localUpdatedAt = 3L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
                lastSyncError = null, deletedAt = null,
            ),
            Trip(
                id = "t2", businessId = "biz-1", tripReference = "TR-20261219-AAA222",
                vesselId = "v1", captainId = "captain-1", captainNameSnapshot = "Captain A",
                status = TripStatus.DRAFT, departureAt = 900L, returnAt = null,
                generalArea = "North", notes = null, submittedAt = null, createdAt = 1L,
                localUpdatedAt = 2L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
                lastSyncError = null, deletedAt = null,
            ),
            Trip(
                id = "t3", businessId = "biz-1", tripReference = "TR-20261218-AAA333",
                vesselId = "v1", captainId = "captain-1", captainNameSnapshot = "Captain A",
                status = TripStatus.SUBMITTED, departureAt = 800L, returnAt = null,
                generalArea = "North", notes = null, submittedAt = 850L, createdAt = 1L,
                localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
                lastSyncError = null, deletedAt = null,
            ),
        ),
    )

    @Test
    fun exposesBusinessStatsFeaturedTripRecentTripsAndAttentionState() = runBlocking {
        val s = store()
        val sync = StubSyncRepository(
            SyncStatus(pendingCount = 2, conflictTripIds = setOf("t1")),
        )
        val pending = PendingRepository(2)
        val monitor = MutableConnectivityMonitor(true)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = HomeViewModel(
                FakeTripRepository(s),
                FakeVesselRepository(s),
                FakeBusinessRepository(s),
                FakeReportRepository(s),
                FakeAuthRepository(s),
                sync,
                pending,
                monitor,
                scope,
            )
            val state = withTimeout(2000) { vm.state.first { !it.isLoading && it.totalTrips == 3 } }
            assertEquals("Atlantic Fleet", state.businessName)
            assertEquals("DZD", state.currencyCode)
            assertEquals("OA", state.initials)
            assertEquals(3, state.totalTrips)
            assertEquals(1, state.activeTrips)
            assertEquals(1, state.draftTrips)
            assertEquals(1, state.submittedTrips)
            assertEquals(1, state.vesselCount)
            assertEquals(2, state.pendingCount)
            assertEquals(1, state.conflictCount)
            assertEquals("t1", state.featuredTrip?.trip?.id)
            assertEquals("Amira", state.featuredTrip?.vesselName)
            assertEquals(3, state.recentTrips.size)
            assertEquals(0L, state.totalRevenueMinor)
            assertEquals(0L, state.totalOperatingCostMinor)
            assertEquals(0L, state.totalEstimatedResultMinor)

            monitor.online.value = false
            val offline = withTimeout(2000) { vm.state.first { !it.isOnline } }
            assertFalse(offline.isOnline)

            monitor.online.value = true
            sync.status.value = SyncStatus(pendingCount = 0, conflictTripIds = emptySet())
            pending.count.value = 0
            val clean = withTimeout(2000) {
                vm.state.first {
                    it.pendingCount == 0 && it.conflictCount == 0 && it.isOnline
                }
            }
            assertEquals(0, clean.pendingCount)
        } finally {
            scope.cancel()
        }
    }
}
