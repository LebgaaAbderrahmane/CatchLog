package com.lebgaa.catchlog.ui.trips

import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TripListFilterViewModelTest {

    private fun millis(text: String): Long = Instant.parse(text).toEpochMilli()

    private fun vessel(id: String, name: String) = Vessel(
        id = id,
        businessId = "biz-1",
        name = name,
        registrationNumber = null,
        notes = null,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun trip(
        id: String,
        status: TripStatus,
        departure: String,
        vesselId: String,
        area: String?,
        notes: String?,
        localUpdatedAt: Long = 1L,
        captainId: String = "captain-1",
    ) = Trip(
        id = id,
        businessId = "biz-1",
        tripReference = "TR-20261220-${id.uppercase().padEnd(6, '0').take(6)}",
        vesselId = vesselId,
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = millis(departure),
        returnAt = null,
        generalArea = area,
        notes = notes,
        submittedAt = if (status == TripStatus.SUBMITTED) millis(departure) + 1000 else null,
        createdAt = 1L,
        localUpdatedAt = localUpdatedAt,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun store(trips: List<Trip>): FakeCatchLogStore = FakeCatchLogStore(
        initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
        initialProfile = UserProfile(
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
        ),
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
        initialVessels = listOf(vessel("v1", "Amira"), vessel("v2", "Salam")),
        initialTrips = trips,
    )

    private fun viewModel(s: FakeCatchLogStore) = TripListViewModel(
        FakeTripRepository(s),
        FakeVesselRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        CoroutineScope(Dispatchers.Unconfined),
    )

    private val fixtureTrips = listOf(
        trip("t1", TripStatus.DRAFT, "2026-12-15T10:00:00Z", "v1", "North Bank", "Calm sea", localUpdatedAt = 10L),
        trip("t2", TripStatus.ACTIVE, "2026-12-20T10:00:00Z", "v2", "East Shelf", "Tuna run", localUpdatedAt = 30L),
        trip("t3", TripStatus.SUBMITTED, "2026-12-10T10:00:00Z", "v1", "North Bank", "Submitted", localUpdatedAt = 20L),
    )

    @Test
    fun defaultOrderSearchStatusAndVesselFilters() = runBlocking {
        val vm = viewModel(store(fixtureTrips))
        val initial = vm.state.first { !it.isLoading }
        assertEquals(listOf("t2", "t1", "t3"), initial.items.map { it.trip.id })
        assertEquals(3, initial.resultCount)
        assertFalse(initial.isFiltered)

        vm.onSearchChanged("  north ")
        assertEquals(listOf("t1", "t3"), vm.state.first { it.search == "  north " }.items.map { it.trip.id })

        vm.onSearchChanged("amira")
        assertEquals(listOf("t1", "t3"), vm.state.first { it.search == "amira" }.items.map { it.trip.id })

        vm.onSearchChanged("tuna")
        assertEquals(listOf("t2"), vm.state.first { it.search == "tuna" }.items.map { it.trip.id })

        vm.onSearchChanged("%_")
        val noResults = vm.state.first { it.search == "%_" }
        assertTrue(noResults.items.isEmpty())
        assertTrue(noResults.hasNoResults)
        assertFalse(noResults.isEmpty)

        vm.clearFilters()
        vm.onStatusSelected(TripStatus.ACTIVE)
        assertEquals(listOf("t2"), vm.state.first { it.status == TripStatus.ACTIVE }.items.map { it.trip.id })

        vm.onStatusSelected(null)
        vm.onVesselSelected("v2")
        assertEquals(listOf("t2"), vm.state.first { it.vesselId == "v2" }.items.map { it.trip.id })
    }

    @Test
    fun dateRangeIsInclusiveAndComposesWithStatus() = runBlocking {
        val vm = viewModel(store(fixtureTrips))
        vm.onDepartureFromChanged("2026-12-15")
        val fromState = vm.state.first { it.departureFromText == "2026-12-15" }
        assertEquals(listOf("t2", "t1"), fromState.items.map { it.trip.id })

        vm.onDepartureToChanged("2026-12-15")
        val exact = vm.state.first { it.departureToText == "2026-12-15" }
        assertEquals(listOf("t1"), exact.items.map { it.trip.id })

        vm.clearFilters()
        vm.onDepartureFromChanged("2026-12-15")
        vm.onDepartureToChanged("2026-12-20")
        vm.onStatusSelected(TripStatus.ACTIVE)
        val combined = vm.state.first { it.status == TripStatus.ACTIVE }
        assertEquals(listOf("t2"), combined.items.map { it.trip.id })
    }

    @Test
    fun invalidDatesShowErrorsAndSortingIsDeterministic() = runBlocking {
        val ties = fixtureTrips + trip(
            id = "t0", status = TripStatus.DRAFT, departure = "2026-12-20T10:00:00Z",
            vesselId = "v1", area = null, notes = null, localUpdatedAt = 30L,
        )
        val vm = viewModel(store(ties))
        vm.onDepartureFromChanged("2026-12-20")
        vm.onDepartureToChanged("2026-12-10")
        val range = vm.state.first { it.departureToText == "2026-12-10" }
        assertEquals(ValidationCode.INVALID_DATE_RANGE, range.errors["departureTo"]?.code)

        vm.clearFilters()
        vm.onDepartureFromChanged("bad-date")
        assertEquals(
            ValidationCode.INVALID_FORMAT,
            vm.state.first { it.departureFromText == "bad-date" }.errors["departureFrom"]?.code,
        )

        vm.clearFilters()
        vm.onSortSelected(TripSort.DEPARTURE_NEWEST)
        val newest = vm.state.first { it.sort == TripSort.DEPARTURE_NEWEST }
        assertEquals(listOf("t0", "t2", "t1", "t3"), newest.items.map { it.trip.id })

        vm.onSortSelected(TripSort.DEPARTURE_OLDEST)
        val oldest = vm.state.first { it.sort == TripSort.DEPARTURE_OLDEST }
        assertEquals(listOf("t3", "t1", "t0", "t2"), oldest.items.map { it.trip.id })

        vm.onSortSelected(TripSort.RECENTLY_UPDATED)
        val recent = vm.state.first { it.sort == TripSort.RECENTLY_UPDATED }
        assertEquals(listOf("t0", "t2", "t3", "t1"), recent.items.map { it.trip.id })
    }

    @Test
    fun emptyStoreDiffersFromNoResults() = runBlocking {
        val vm = viewModel(store(emptyList()))
        val empty = vm.state.first { !it.isLoading }
        assertTrue(empty.isEmpty)
        assertFalse(empty.hasNoResults)

        vm.onSearchChanged("anything")
        val noResults = vm.state.first { it.search == "anything" }
        assertTrue(noResults.hasNoResults)
        assertFalse(noResults.isEmpty)
        assertTrue(noResults.hasActiveControls)
    }
}
