package com.lebgaa.catchlog.ui.trips

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeReportRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripViewModelsTest {

    private fun vessel(id: String = "v1", name: String = "Amira") = Vessel(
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

    private fun store(
        role: UserRole = UserRole.CAPTAIN,
        trips: List<Trip> = emptyList(),
        vessels: List<Vessel> = listOf(vessel()),
    ): FakeCatchLogStore {
        val userId = if (role == UserRole.OWNER) "owner-1" else "captain-1"
        return FakeCatchLogStore(
            clock = { 5_000L },
            initialSession = SessionState.Authenticated(userId, "user@example.test"),
            initialProfile = UserProfile(
                id = userId,
                fullName = if (role == UserRole.OWNER) "Owner One" else "Captain One",
                phone = null,
                businessId = "biz-1",
                role = role,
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
            initialVessels = vessels,
            initialTrips = trips,
        )
    }

    private fun trip(
        id: String = "t1",
        status: TripStatus = TripStatus.DRAFT,
        captainId: String = "captain-1",
    ) = Trip(
        id = id,
        businessId = "biz-1",
        tripReference = "TR-20261220-ABC123",
        vesselId = "v1",
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = 1_765_000_000_000L,
        returnAt = null,
        generalArea = "North",
        notes = "Notes",
        submittedAt = if (status == TripStatus.SUBMITTED) 2_000L else null,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    @Test
    fun editorValidatesDatesAndCreatesDraftTrip() = runBlocking {
        val s = store()
        val vm = TripEditorViewModel(
            FakeTripRepository(s),
            FakeVesselRepository(s),
            null,
            CoroutineScope(Dispatchers.Unconfined),
        )
        assertEquals(listOf("Amira"), vm.state.value.vesselOptions.map { it.name })
        vm.save()
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["vesselId"]?.code)
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["departureAt"]?.code)

        vm.onVesselSelected("v1")
        vm.onDepartureChanged("2026-12-20 08:00")
        vm.onReturnChanged("2026-12-20 06:00")
        vm.save()
        assertEquals(ValidationCode.INVALID_DATE_RANGE, vm.state.value.errors["returnAt"]?.code)

        vm.onReturnChanged("2026-12-20 16:00")
        vm.onGeneralAreaChanged("North Bank")
        vm.save()
        assertEquals(TripEditorEvent.Saved, vm.events.first())
        val created = s.trips.value.single()
        assertEquals(TripStatus.DRAFT, created.status)
        assertEquals("captain-1", created.captainId)
        assertEquals("North Bank", created.generalArea)
        assertTrue(created.tripReference.startsWith("TR-"))
    }

    @Test
    fun editorLoadsExistingTripAndRejectsMalformedInput() = runBlocking {
        val s = store(trips = listOf(trip()))
        val vm = TripEditorViewModel(
            FakeTripRepository(s),
            FakeVesselRepository(s),
            "t1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        assertEquals("v1", vm.state.value.vesselId)
        assertEquals(TripStatus.DRAFT, vm.state.value.status)
        vm.onDepartureChanged("not-a-date")
        vm.save()
        assertEquals(ValidationCode.INVALID_FORMAT, vm.state.value.errors["departureAt"]?.code)

        vm.onDepartureChanged("2026-12-20 09:30")
        vm.onNotesChanged("Updated notes")
        vm.save()
        assertEquals(TripEditorEvent.Saved, vm.events.first())
        assertEquals("Updated notes", s.trips.value.single().notes)
    }

    @Test
    fun detailCapabilitiesFollowRoleAndStatus() = runBlocking {
        val ownerStore = store(role = UserRole.OWNER, trips = listOf(trip()))
        val ownerVm = TripDetailViewModel(
            FakeTripRepository(ownerStore),
            FakeVesselRepository(ownerStore),
            FakeReportRepository(ownerStore),
            AuthMembershipProvider(FakeAuthRepository(ownerStore)),
            "t1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        val ownerState = ownerVm.state.first { !it.isLoading }
        assertFalse(ownerState.canEdit)
        assertFalse(ownerState.canDelete)
        assertFalse(ownerState.canStart)
        assertFalse(ownerState.canSubmit)

        val captainStore = store(trips = listOf(trip(status = TripStatus.SUBMITTED)))
        val captainVm = TripDetailViewModel(
            FakeTripRepository(captainStore),
            FakeVesselRepository(captainStore),
            FakeReportRepository(captainStore),
            AuthMembershipProvider(FakeAuthRepository(captainStore)),
            "t1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        val submittedState = captainVm.state.first { !it.isLoading }
        assertTrue(submittedState.trip != null)
        assertFalse(submittedState.canEdit)
        assertFalse(submittedState.canDelete)
        assertFalse(submittedState.canStart)
        assertFalse(submittedState.canSubmit)
    }

    @Test
    fun detailStartSubmitAndDeleteOperationsAndErrors() = runBlocking {
        val s = store(trips = listOf(trip()))
        val repo = FakeTripRepository(s)
        val vm = TripDetailViewModel(
            repo,
            FakeVesselRepository(s),
            FakeReportRepository(s),
            AuthMembershipProvider(FakeAuthRepository(s)),
            "t1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        vm.startTrip()
        assertEquals(TripStatus.ACTIVE, s.trips.value.single().status)
        vm.submitTrip()
        assertEquals(R.string.trip_error_submission_required, vm.state.value.errorRes)

        s.catches.value = listOf(
            CatchEntry(
                id = "c1", businessId = "biz-1", tripId = "t1", species = "Sardine",
                weightGrams = 1000L, qualityGrade = null, notes = null, createdAt = 1L,
                localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.PENDING,
                lastSyncError = null, deletedAt = null,
            ),
        )
        s.sales.value = listOf(
            Sale(
                id = "s1", businessId = "biz-1", tripId = "t1", species = "Sardine",
                weightGrams = 1000L, buyerName = null, totalAmountMinor = 1000L,
                soldAt = 1_000L, createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = null,
                syncState = SyncState.PENDING, lastSyncError = null, deletedAt = null,
            ),
        )
        vm.submitTrip()
        assertEquals(TripStatus.SUBMITTED, s.trips.value.single().status)
        assertTrue(s.trips.value.single().submittedAt != null)

        val draftStore = store(trips = listOf(trip(id = "draft-1")))
        val draftVm = TripDetailViewModel(
            FakeTripRepository(draftStore),
            FakeVesselRepository(draftStore),
            FakeReportRepository(draftStore),
            AuthMembershipProvider(FakeAuthRepository(draftStore)),
            "draft-1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        draftVm.deleteTrip()
        assertEquals(TripDetailEvent.Deleted, draftVm.events.first())
        assertTrue(draftStore.trips.value.single().deletedAt != null)
    }

    @Test
    fun otherCaptainCannotObserveTrip() = runBlocking {
        val s = store(trips = listOf(trip(captainId = "captain-other")))
        val vm = TripDetailViewModel(
            FakeTripRepository(s),
            FakeVesselRepository(s),
            FakeReportRepository(s),
            AuthMembershipProvider(FakeAuthRepository(s)),
            "t1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        val state = vm.state.first { !it.isLoading }
        assertNull(state.trip)
    }

    @Test
    fun tripExportProducesDeterministicCsvWithoutMutatingTrip() = runBlocking {
        val s = store(role = UserRole.OWNER, trips = listOf(trip(id = "t1", status = TripStatus.SUBMITTED)))
        s.catches.value = listOf(
            CatchEntry(
                id = "c1", businessId = "biz-1", tripId = "t1", species = "Sardine",
                weightGrams = 1500L, qualityGrade = "A", notes = "Iced", createdAt = 1L,
                localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.CLEAN,
                lastSyncError = null, deletedAt = null,
            ),
        )
        s.sales.value = listOf(
            Sale(
                id = "s1", businessId = "biz-1", tripId = "t1", species = "Sardine",
                weightGrams = 1000L, buyerName = "Market", totalAmountMinor = 10050L,
                soldAt = 1_000L, createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = null,
                syncState = SyncState.CLEAN, lastSyncError = null, deletedAt = null,
            ),
        )
        val vm = TripDetailViewModel(
            FakeTripRepository(s),
            FakeVesselRepository(s),
            FakeReportRepository(s),
            AuthMembershipProvider(FakeAuthRepository(s)),
            "t1",
            CoroutineScope(Dispatchers.Unconfined),
        )
        vm.state.first { !it.isLoading }
        vm.createExport()
        val event = vm.events.first()
        assertTrue(event is TripDetailEvent.ExportReady)
        assertEquals("catchlog-tr-20261220-abc123.csv", (event as TripDetailEvent.ExportReady).fileName)
        val csv = vm.pendingExportCsv()
        assertTrue(csv != null && csv.contains("TR-20261220-ABC123"))
        assertTrue(csv!!.contains("SUMMARY"))
        assertFalse(vm.state.value.isExporting)
        // Read-only export must not dirty or alter the trip.
        assertEquals(SyncState.CLEAN, s.trips.value.single().syncState)
        assertEquals(1L, s.trips.value.single().localUpdatedAt)
        vm.clearPendingExport()
        assertEquals(null, vm.pendingExportCsv())
    }
}
