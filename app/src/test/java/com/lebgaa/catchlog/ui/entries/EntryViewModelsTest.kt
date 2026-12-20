package com.lebgaa.catchlog.ui.entries

import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeTripEntryRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryViewModelsTest {

    private fun vessel() = Vessel(
        id = "v1", businessId = "biz-1", name = "Amira", registrationNumber = null, notes = null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun trip(status: TripStatus = TripStatus.DRAFT, captainId: String = "captain-1") = Trip(
        id = "t1", businessId = "biz-1", tripReference = "TR-20261220-ABC123", vesselId = "v1",
        captainId = captainId, captainNameSnapshot = "Captain One", status = status,
        departureAt = 1_000L, returnAt = null, generalArea = null, notes = null,
        submittedAt = if (status == TripStatus.SUBMITTED) 2_000L else null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun catchEntry(id: String = "c1", tripId: String = "t1") = CatchEntry(
        id = id, businessId = "biz-1", tripId = tripId, species = "Sardine",
        weightGrams = 1500L, qualityGrade = "A", notes = "Fresh", createdAt = 1L,
        localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.PENDING,
        lastSyncError = null, deletedAt = null,
    )

    private fun store(
        role: UserRole = UserRole.CAPTAIN,
        tripStatus: TripStatus = TripStatus.DRAFT,
        captainId: String = "captain-1",
        catches: List<CatchEntry> = emptyList(),
    ): FakeCatchLogStore {
        val userId = if (role == UserRole.OWNER) "owner-1" else "captain-1"
        return FakeCatchLogStore(
            clock = { 100L },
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
                id = "biz-1", ownerId = "owner-1", name = "Atlantic Fleet", currencyCode = "DZD",
                createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L,
                syncState = SyncState.CLEAN, lastSyncError = null,
            ),
            initialVessels = listOf(vessel()),
            initialTrips = listOf(trip(tripStatus, captainId)),
            initialCatches = catches,
        )
    }

    private fun editor(
        s: FakeCatchLogStore,
        entryId: String? = null,
    ) = EntryEditorViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.CATCH,
        entryId,
        CoroutineScope(Dispatchers.Unconfined),
    )

    private fun list(s: FakeCatchLogStore) = EntryListViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.CATCH,
        CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun catchValidationCreateUpdateDeleteAndListFlow() = runBlocking {
        val s = store()
        val vm = editor(s)
        assertFalse(vm.state.value.isReadOnly)
        vm.save()
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["species"]?.code)
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["weightGrams"]?.code)

        vm.onSpeciesChanged("Sardine")
        vm.onWeightChanged("12.5")
        vm.save()
        assertEquals(ValidationCode.INVALID_FORMAT, vm.state.value.errors["weightGrams"]?.code)

        vm.onWeightChanged("0")
        vm.save()
        assertEquals(ValidationCode.OUT_OF_RANGE, vm.state.value.errors["weightGrams"]?.code)

        vm.onWeightChanged("-5")
        vm.save()
        assertEquals(ValidationCode.OUT_OF_RANGE, vm.state.value.errors["weightGrams"]?.code)

        vm.onWeightChanged("1500")
        vm.onQualityChanged("A")
        vm.onNotesChanged("Fresh catch")
        vm.save()
        assertEquals(EntryEditorEvent.Saved, vm.events.first())
        val created = s.catches.value.single()
        assertEquals(1500L, created.weightGrams)
        assertEquals(SyncState.PENDING, created.syncState)
        assertEquals(listOf("Sardine"), list(s).state.first { !it.isLoading }.items.map { it.title })

        val editVm = editor(s, created.id)
        assertEquals("Sardine", editVm.state.value.species)
        assertEquals("1500", editVm.state.value.weightText)
        editVm.onWeightChanged("2500")
        editVm.save()
        assertEquals(EntryEditorEvent.Saved, editVm.events.first())
        assertEquals(2500L, s.catches.value.single().weightGrams)

        editVm.deleteEntry()
        assertEquals(EntryEditorEvent.Deleted, editVm.events.first())
        assertNotNull(s.catches.value.single().deletedAt)
        assertTrue(list(s).state.first { !it.isLoading }.items.isEmpty())
    }

    @Test
    fun ownerAndSubmittedTripAreReadOnly() = runBlocking {
        val ownerStore = store(role = UserRole.OWNER, catches = listOf(catchEntry()))
        val ownerVm = editor(ownerStore, "c1")
        assertTrue(ownerVm.state.value.isReadOnly)
        assertTrue(list(ownerStore).state.first { !it.isLoading }.items.isNotEmpty())
        assertFalse(list(ownerStore).state.first { !it.isLoading }.canEdit)

        val submittedStore = store(tripStatus = TripStatus.SUBMITTED, catches = listOf(catchEntry()))
        val submittedVm = editor(submittedStore, "c1")
        assertTrue(submittedVm.state.value.isReadOnly)
        assertFalse(list(submittedStore).state.first { !it.isLoading }.canEdit)
    }

    @Test
    fun otherCaptainAndMissingEntryAreUnavailable() = runBlocking {
        val s = store(captainId = "captain-other", catches = listOf(catchEntry()))
        val vm = editor(s, "c1")
        assertEquals(com.lebgaa.catchlog.R.string.entry_not_found, vm.state.value.errorRes)
        assertTrue(list(s).state.first { !it.isLoading }.items.isEmpty())
    }
}
