package com.lebgaa.catchlog.ui.vessels

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.domain.model.Business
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
import org.junit.Assert.assertTrue
import org.junit.Test

class VesselViewModelsTest {

    private fun vessel(id: String, name: String, deletedAt: Long? = null) = Vessel(
        id = id,
        businessId = "biz-1",
        name = name,
        registrationNumber = "DZ-1",
        notes = "Notes",
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun store(
        role: UserRole = UserRole.OWNER,
        vessels: List<Vessel> = emptyList(),
        trips: List<Trip> = emptyList(),
    ): FakeCatchLogStore {
        val userId = if (role == UserRole.OWNER) "owner-1" else "captain-1"
        return FakeCatchLogStore(
            initialSession = SessionState.Authenticated(userId, "user@example.test"),
            initialProfile = UserProfile(
                id = userId,
                fullName = "User One",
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
                name = "Business One",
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

    @Test
    fun listExposesRoleAndActiveVesselsWithoutTombstones() = runBlocking {
        val s = store(vessels = listOf(vessel("v1", "Amira"), vessel("v2", "Deleted", deletedAt = 9L)))
        val vm = VesselListViewModel(
            FakeVesselRepository(s),
            AuthMembershipProvider(FakeAuthRepository(s)),
            CoroutineScope(Dispatchers.Unconfined),
        )
        val state = vm.state.first { !it.isLoading }
        assertEquals(UserRole.OWNER, state.role)
        assertEquals(listOf("Amira"), state.vessels.map { it.name })
    }

    @Test
    fun editorValidatesDuplicateNameAndCreatesVessel() = runBlocking {
        val s = store(vessels = listOf(vessel("v1", "Amira")))
        val repo = FakeVesselRepository(s)
        val vm = VesselEditorViewModel(repo, null, CoroutineScope(Dispatchers.Unconfined))
        vm.onNameChanged("   ")
        vm.save()
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["name"]?.code)

        vm.onNameChanged("amira")
        vm.save()
        assertEquals(ValidationCode.DUPLICATE_NAME, vm.state.value.errors["name"]?.code)

        vm.onNameChanged("Salam")
        vm.save()
        assertEquals(VesselEditorEvent.Saved, vm.events.first())
        assertTrue(s.vessels.value.any { it.name == "Salam" })
    }

    @Test
    fun editorLoadsAndUpdatesExistingVessel() = runBlocking {
        val s = store(vessels = listOf(vessel("v1", "Amira")))
        val vm = VesselEditorViewModel(FakeVesselRepository(s), "v1", CoroutineScope(Dispatchers.Unconfined))
        assertEquals("Amira", vm.state.value.name)
        vm.onNameChanged("Amira Two")
        vm.save()
        assertEquals(VesselEditorEvent.Saved, vm.events.first())
        assertEquals("Amira Two", s.vessels.value.single().name)
    }

    @Test
    fun referencedVesselDeletionShowsInUseErrorAndUnreferencedDeletes() = runBlocking {
        val trip = Trip(
            id = "t1",
            businessId = "biz-1",
            tripReference = "TR-20261220-ABC123",
            vesselId = "v1",
            captainId = "captain-1",
            captainNameSnapshot = "Captain One",
            status = TripStatus.DRAFT,
            departureAt = 1000L,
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
        )
        val s = store(vessels = listOf(vessel("v1", "Amira"), vessel("v2", "Salam")), trips = listOf(trip))
        val repo = FakeVesselRepository(s)
        val provider = AuthMembershipProvider(FakeAuthRepository(s))

        val usedVm = VesselDetailViewModel(repo, provider, "v1", CoroutineScope(Dispatchers.Unconfined))
        usedVm.deleteVessel()
        assertEquals(R.string.vessel_error_in_use, usedVm.state.value.errorRes)
        assertFalse(s.vessels.value.first { it.id == "v1" }.deletedAt != null)

        val freeVm = VesselDetailViewModel(repo, provider, "v2", CoroutineScope(Dispatchers.Unconfined))
        freeVm.deleteVessel()
        assertEquals(VesselDetailEvent.Deleted, freeVm.events.first())
        assertTrue(s.vessels.value.first { it.id == "v2" }.deletedAt != null)
    }
}
