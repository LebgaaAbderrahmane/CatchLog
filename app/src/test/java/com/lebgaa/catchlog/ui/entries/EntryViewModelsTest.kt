package com.lebgaa.catchlog.ui.entries

import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeTripEntryRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import androidx.lifecycle.SavedStateHandle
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

    private fun catchEntry(
        id: String = "c1",
        tripId: String = "t1",
        species: String = "Sardine",
    ) = CatchEntry(
        id = id, businessId = "biz-1", tripId = tripId, species = species,
        weightGrams = 1500L, qualityGrade = "A", notes = "Fresh", createdAt = 1L,
        localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.PENDING,
        lastSyncError = null, deletedAt = null,
    )

    private fun saleEntry(
        id: String = "s1",
        species: String = "Mackerel",
    ) = Sale(
        id = id, businessId = "biz-1", tripId = "t1", species = species,
        weightGrams = 2000L, buyerName = "Fresh Fish Co.", totalAmountMinor = 15050L,
        soldAt = 1_765_000_000_000L, createdAt = 1L, localUpdatedAt = 1L,
        remoteUpdatedAt = null, syncState = SyncState.CLEAN, lastSyncError = null,
        deletedAt = null,
    )

    private fun store(
        role: UserRole = UserRole.CAPTAIN,
        tripStatus: TripStatus = TripStatus.DRAFT,
        captainId: String = "captain-1",
        catches: List<CatchEntry> = emptyList(),
        sales: List<Sale> = emptyList(),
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
            initialSales = sales,
        )
    }

    private fun editor(
        s: FakeCatchLogStore,
        entryId: String? = null,
    ) = EntryEditorViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        FakeBusinessRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.CATCH,
        entryId,
        CoroutineScope(Dispatchers.Unconfined),
    )

    private fun list(s: FakeCatchLogStore) = EntryListViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        FakeBusinessRepository(s),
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

    private fun expenseEditor(
        s: FakeCatchLogStore,
        entryId: String? = null,
    ) = EntryEditorViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        FakeBusinessRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.EXPENSE,
        entryId,
        CoroutineScope(Dispatchers.Unconfined),
    )

    private fun expenseList(s: FakeCatchLogStore) = EntryListViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        FakeBusinessRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.EXPENSE,
        CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun expenseValidationExactMoneyCreateUpdateDeleteAndListFlow() = runBlocking {
        val s = store()
        val vm = expenseEditor(s)
        assertFalse(vm.state.value.isReadOnly)
        assertEquals("DZD", vm.state.value.currencyCode)
        vm.save()
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["amountMinor"]?.code)
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["incurredAt"]?.code)

        vm.onAmountChanged("12.345")
        vm.onDateTimeChanged("bad-date")
        vm.save()
        assertEquals(ValidationCode.INVALID_FORMAT, vm.state.value.errors["amountMinor"]?.code)
        assertEquals(ValidationCode.INVALID_FORMAT, vm.state.value.errors["incurredAt"]?.code)

        vm.onAmountChanged("0")
        vm.save()
        assertEquals(ValidationCode.OUT_OF_RANGE, vm.state.value.errors["amountMinor"]?.code)

        vm.onAmountChanged("-1.00")
        vm.save()
        assertEquals(ValidationCode.OUT_OF_RANGE, vm.state.value.errors["amountMinor"]?.code)

        vm.onAmountChanged("45.5")
        vm.onCategorySelected(com.lebgaa.catchlog.domain.model.ExpenseCategory.BAIT)
        vm.onDateTimeChanged("2026-12-20 09:00")
        vm.onNotesChanged("Bait restock")
        vm.save()
        assertEquals(EntryEditorEvent.Saved, vm.events.first())
        val created = s.expenses.value.single()
        assertEquals(4550L, created.amountMinor)
        assertEquals(com.lebgaa.catchlog.domain.model.ExpenseCategory.BAIT, created.category)
        assertEquals(SyncState.PENDING, created.syncState)
        val listItem = expenseList(s).state.first { !it.isLoading }.items.single()
        assertEquals("BAIT · 45.50 DZD", listItem.title)
        assertEquals("Bait restock", listItem.details)

        val editVm = expenseEditor(s, created.id)
        assertEquals("45.50", editVm.state.value.amountText)
        assertEquals("2026-12-20 09:00", editVm.state.value.dateTimeText)
        editVm.onAmountChanged("50")
        editVm.save()
        assertEquals(EntryEditorEvent.Saved, editVm.events.first())
        assertEquals(5000L, s.expenses.value.single().amountMinor)

        editVm.deleteEntry()
        assertEquals(EntryEditorEvent.Deleted, editVm.events.first())
        assertNotNull(s.expenses.value.single().deletedAt)
        assertTrue(expenseList(s).state.first { !it.isLoading }.items.isEmpty())
    }

    @Test
    fun expenseReadOnlyStatesAndOtherCaptainIsolation() = runBlocking {
        val ownerStore = store(role = UserRole.OWNER)
        assertTrue(expenseEditor(ownerStore).state.value.isReadOnly)
        val submittedStore = store(tripStatus = TripStatus.SUBMITTED)
        assertTrue(expenseEditor(submittedStore).state.value.isReadOnly)
        val otherStore = store(captainId = "captain-other")
        assertEquals(
            com.lebgaa.catchlog.R.string.entry_not_found,
            expenseEditor(otherStore).state.value.errorRes,
        )
    }

    private fun saleEditor(
        s: FakeCatchLogStore,
        entryId: String? = null,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = EntryEditorViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        FakeBusinessRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.SALE,
        entryId,
        CoroutineScope(Dispatchers.Unconfined),
        savedStateHandle,
    )

    private fun saleList(s: FakeCatchLogStore) = EntryListViewModel(
        FakeTripEntryRepository(s),
        FakeTripRepository(s),
        FakeBusinessRepository(s),
        AuthMembershipProvider(FakeAuthRepository(s)),
        "t1",
        EntryType.SALE,
        CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun saleValidationIntegerGramsExactAmountCreateUpdateDeleteAndListFlow() = runBlocking {
        val s = store(catches = listOf(catchEntry(species = "Mackerel")))
        val vm = saleEditor(s)
        assertFalse(vm.state.value.isReadOnly)
        vm.save()
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["species"]?.code)
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["weightGrams"]?.code)
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["totalAmountMinor"]?.code)
        assertEquals(ValidationCode.REQUIRED, vm.state.value.errors["soldAt"]?.code)

        vm.onSpeciesChanged("Mackerel")
        vm.onWeightChanged("2000")
        vm.onAmountChanged("150.5")
        vm.onDateTimeChanged("2026-12-20 11:30")
        vm.onBuyerChanged("Fresh Fish Co.")
        vm.save()
        assertEquals(EntryEditorEvent.Saved, vm.events.first())
        val created = s.sales.value.single()
        assertEquals(2000L, created.weightGrams)
        assertEquals(15050L, created.totalAmountMinor)
        assertEquals("Fresh Fish Co.", created.buyerName)
        assertEquals(SyncState.PENDING, created.syncState)
        val listItem = saleList(s).state.first { !it.isLoading }.items.single()
        assertEquals("Mackerel · 150.50 DZD", listItem.title)
        assertEquals("2 kg · 2026-12-20 11:30", listItem.subtitle)
        assertEquals("Fresh Fish Co.", listItem.details)

        val editVm = saleEditor(s, created.id)
        assertEquals("150.50", editVm.state.value.amountText)
        assertEquals("Mackerel", editVm.state.value.species)
        editVm.onAmountChanged("150.75")
        editVm.onWeightChanged("0")
        editVm.save()
        assertEquals(ValidationCode.OUT_OF_RANGE, editVm.state.value.errors["weightGrams"]?.code)
        editVm.onWeightChanged("2500")
        editVm.save()
        assertEquals(EntryEditorEvent.Saved, editVm.events.first())
        assertEquals(15075L, s.sales.value.single().totalAmountMinor)

        editVm.deleteEntry()
        assertEquals(EntryEditorEvent.Deleted, editVm.events.first())
        assertNotNull(s.sales.value.single().deletedAt)
        assertTrue(saleList(s).state.first { !it.isLoading }.items.isEmpty())
    }

    @Test
    fun saleAvailableSpeciesFollowsTripCatchesAndRestoresDraft() = runBlocking {
        val s = store(
            catches = listOf(
                catchEntry(id = "c1", species = "Sardine"),
                catchEntry(id = "c2", species = "maquereau"),
                catchEntry(id = "c3", species = "Saumon"),
                catchEntry(id = "c4", species = "Unknown Fish"),
            ),
        )
        val newSale = saleEditor(s)
        assertFalse(newSale.state.value.isLoading)
        assertTrue(newSale.state.value.tripHasCatches)
        assertEquals(
            listOf("Mackerel", "Salmon", "Sardine"),
            newSale.state.value.availableSaleSpecies.map { it.name },
        )

        val restoredNewSale = saleEditor(
            s,
            savedStateHandle = SavedStateHandle(mapOf("entryEditor.species" to "Mackerel")),
        )
        assertEquals("Mackerel", restoredNewSale.state.value.species)
        assertEquals(
            listOf("Mackerel", "Salmon", "Sardine"),
            restoredNewSale.state.value.availableSaleSpecies.map { it.name },
        )

        val noCatchSale = saleEditor(store())
        assertFalse(noCatchSale.state.value.tripHasCatches)
        assertTrue(noCatchSale.state.value.availableSaleSpecies.isEmpty())

        val unmatchedSale = saleEditor(store(catches = listOf(catchEntry(species = "Unknown Fish"))))
        assertTrue(unmatchedSale.state.value.tripHasCatches)
        assertTrue(unmatchedSale.state.value.availableSaleSpecies.isEmpty())

        val existingStore = store(
            catches = listOf(catchEntry(species = "Mackerel")),
            sales = listOf(saleEntry()),
        )
        val loadedSale = saleEditor(existingStore, "s1")
        assertEquals("Mackerel", loadedSale.state.value.species)
        assertTrue(loadedSale.state.value.tripHasCatches)
        assertEquals(
            listOf("Mackerel"),
            loadedSale.state.value.availableSaleSpecies.map { it.name },
        )

        val restoredExistingSale = saleEditor(
            existingStore,
            "s1",
            SavedStateHandle(
                mapOf(
                    "entryEditor.species" to "Sardine",
                    "entryEditor.amountText" to "99",
                ),
            ),
        )
        assertEquals("Sardine", restoredExistingSale.state.value.species)
        assertEquals("99", restoredExistingSale.state.value.amountText)
        assertTrue(restoredExistingSale.state.value.tripHasCatches)
        assertEquals(
            listOf("Mackerel"),
            restoredExistingSale.state.value.availableSaleSpecies.map { it.name },
        )
    }

    @Test
    fun saleReadOnlyStatesAndOtherCaptainIsolation() = runBlocking {
        val ownerStore = store(role = UserRole.OWNER)
        assertTrue(saleEditor(ownerStore).state.value.isReadOnly)
        val submittedStore = store(tripStatus = TripStatus.SUBMITTED)
        assertTrue(saleEditor(submittedStore).state.value.isReadOnly)
        val otherStore = store(captainId = "captain-other")
        assertEquals(
            com.lebgaa.catchlog.R.string.entry_not_found,
            saleEditor(otherStore).state.value.errorRes,
        )
    }
}
