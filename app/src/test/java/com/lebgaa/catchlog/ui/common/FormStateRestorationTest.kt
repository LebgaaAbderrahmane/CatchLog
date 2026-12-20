package com.lebgaa.catchlog.ui.common

import androidx.lifecycle.SavedStateHandle
import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeTripEntryRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.auth.LoginViewModel
import com.lebgaa.catchlog.ui.auth.SignupMode
import com.lebgaa.catchlog.ui.auth.SignupViewModel
import com.lebgaa.catchlog.ui.entries.EntryEditorViewModel
import com.lebgaa.catchlog.ui.entries.EntryType
import com.lebgaa.catchlog.ui.profile.ProfileEditViewModel
import com.lebgaa.catchlog.ui.trips.TripEditorViewModel
import com.lebgaa.catchlog.ui.trips.TripListViewModel
import com.lebgaa.catchlog.ui.vessels.VesselEditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormStateRestorationTest {

    private fun profile(
        role: UserRole = UserRole.CAPTAIN,
        fullName: String = "Captain One",
        phone: String? = null,
    ) = UserProfile(
        id = if (role == UserRole.OWNER) "owner-1" else "captain-1",
        fullName = fullName,
        phone = phone,
        businessId = "biz-1",
        role = role,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )

    private fun vessel() = Vessel(
        id = "v1",
        businessId = "biz-1",
        name = "Amira",
        registrationNumber = "DZ-1",
        notes = "Coastal",
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun trip(status: TripStatus = TripStatus.DRAFT) = Trip(
        id = "t1",
        businessId = "biz-1",
        tripReference = "TR-20261220-ABC123",
        vesselId = "v1",
        captainId = "captain-1",
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = 1_000L,
        returnAt = null,
        generalArea = "North Bank",
        notes = "Baseline",
        submittedAt = if (status == TripStatus.SUBMITTED) 2_000L else null,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun store(
        role: UserRole = UserRole.CAPTAIN,
        vessels: List<Vessel> = listOf(vessel()),
        trips: List<Trip> = listOf(trip()),
        catches: List<CatchEntry> = emptyList(),
        expenses: List<Expense> = emptyList(),
    ) = FakeCatchLogStore(
        clock = { 100L },
        initialSession = SessionState.Authenticated(
            if (role == UserRole.OWNER) "owner-1" else "captain-1",
            "user@example.test",
        ),
        initialProfile = profile(role = role, phone = "+111"),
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
        initialCatches = catches,
        initialExpenses = expenses,
    )

    private fun SavedStateHandle.containsStoredValue(value: String): Boolean =
        keys().any { key -> get<Any?>(key) == value }

    @Test
    fun loginRestoresEmailButNeverPersistsPassword() {
        val handle = SavedStateHandle(mapOf("login.email" to "saved@example.test"))
        val vm = LoginViewModel(FakeAuthRepository(FakeCatchLogStore()), savedStateHandle = handle)
        assertEquals("saved@example.test", vm.state.value.email)

        vm.onEmailChanged("new@example.test")
        vm.onPasswordChanged("TopSecret123!")
        assertEquals("new@example.test", handle.get<String>("login.email"))
        assertFalse(handle.keys().any { it.contains("password", ignoreCase = true) })
        assertFalse(handle.containsStoredValue("TopSecret123!"))

        val restored = LoginViewModel(FakeAuthRepository(FakeCatchLogStore()), savedStateHandle = handle)
        assertEquals("new@example.test", restored.state.value.email)
        assertEquals("", restored.state.value.password)
    }

    @Test
    fun signupRestoresOrdinaryFieldsAndNeverPersistsPassword() {
        val saved = store()
        val handle = SavedStateHandle()
        val vm = SignupViewModel(FakeAuthRepository(saved), SignupMode.OWNER, savedStateHandle = handle)
        vm.onFullNameChanged("Amina")
        vm.onEmailChanged("amina@example.test")
        vm.onPasswordChanged("SignupSecret123!")
        vm.onBusinessNameChanged("Atlantic Fleet")
        vm.onCurrencyChanged("dzd")
        vm.onInviteCodeChanged("abc123")

        assertFalse(handle.keys().any { it.contains("password", ignoreCase = true) })
        assertFalse(handle.containsStoredValue("SignupSecret123!"))

        val restored = SignupViewModel(FakeAuthRepository(saved), SignupMode.OWNER, savedStateHandle = handle)
        val state = restored.state.value
        assertEquals("Amina", state.fullName)
        assertEquals("amina@example.test", state.email)
        assertEquals("Atlantic Fleet", state.businessName)
        assertEquals("DZD", state.currencyCode)
        assertEquals("abc123", state.inviteCode)
        assertEquals("", state.password)
    }

    @Test
    fun profileEditRestoresDraftWithoutBeingOverwrittenByRepository() = runBlocking {
        val saved = store(role = UserRole.OWNER)
        val handle = SavedStateHandle()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = ProfileEditViewModel(FakeAuthRepository(saved), scope, handle)
            assertEquals("Captain One", vm.state.value.fullName)
            vm.onFullNameChanged("Draft Owner")
            vm.onPhoneChanged("+999")
            assertEquals("Draft Owner", handle.get<String>("profileEdit.fullName"))

            val restored = ProfileEditViewModel(FakeAuthRepository(saved), scope, handle)
            assertEquals("Draft Owner", restored.state.value.fullName)
            assertEquals("+999", restored.state.value.phone)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun vesselEditorRestoresInProgressDraft() = runBlocking {
        val s = store()
        val handle = SavedStateHandle()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = VesselEditorViewModel(FakeVesselRepository(s), "v1", scope, handle)
            assertEquals("Amira", vm.state.value.name)
            vm.onNameChanged("Draft Boat")
            vm.onRegistrationChanged("DZ-9")
            vm.onNotesChanged("Edited notes")
            assertTrue(handle.containsStoredValue("Draft Boat"))

            val restored = VesselEditorViewModel(FakeVesselRepository(s), "v1", scope, handle)
            assertEquals("Draft Boat", restored.state.value.name)
            assertEquals("DZ-9", restored.state.value.registrationNumber)
            assertEquals("Edited notes", restored.state.value.notes)
            assertFalse(restored.state.value.isLoading)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun tripEditorRestoresFieldsAndVesselSelection() = runBlocking {
        val s = store()
        val handle = SavedStateHandle()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = TripEditorViewModel(FakeTripRepository(s), FakeVesselRepository(s), null, scope, handle)
            val ready = vm.state.first { it.vesselOptions.isNotEmpty() && !it.isLoading }
            assertEquals("Amira", ready.vesselOptions.single().name)
            vm.onVesselSelected("v1")
            vm.onDepartureChanged("2026-12-20 08:00")
            vm.onReturnChanged("2026-12-20 16:00")
            vm.onGeneralAreaChanged("North Bank")
            vm.onNotesChanged("Draft trip note")
            assertEquals("v1", handle.get<String>("tripEditor.vesselId"))

            val restored = TripEditorViewModel(FakeTripRepository(s), FakeVesselRepository(s), null, scope, handle)
            val restoredState = restored.state.first { !it.isLoading }
            assertEquals("v1", restoredState.vesselId)
            assertEquals("2026-12-20 08:00", restoredState.departureAtText)
            assertEquals("2026-12-20 16:00", restoredState.returnAtText)
            assertEquals("North Bank", restoredState.generalArea)
            assertEquals("Draft trip note", restoredState.notes)

            val editHandle = SavedStateHandle(mapOf("tripEditor.generalArea" to "Edited Area"))
            val editVm = TripEditorViewModel(FakeTripRepository(s), FakeVesselRepository(s), "t1", scope, editHandle)
            val editState = editVm.state.first { !it.isLoading }
            assertTrue(editState.isEditing)
            assertEquals("Edited Area", editState.generalArea)
            assertEquals("TR-20261220-ABC123", editState.reference)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun entryEditorRestoresExpenseDraftCategoryAndReadOnlyState() = runBlocking {
        val s = store()
        val handle = SavedStateHandle()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = EntryEditorViewModel(
                FakeTripEntryRepository(s),
                FakeTripRepository(s),
                FakeBusinessRepository(s),
                AuthMembershipProvider(FakeAuthRepository(s)),
                "t1",
                EntryType.EXPENSE,
                null,
                scope,
                handle,
            )
            assertFalse(vm.state.value.isReadOnly)
            vm.onAmountChanged("45.50")
            vm.onCategorySelected(ExpenseCategory.BAIT)
            vm.onDateTimeChanged("2026-12-20 09:00")
            vm.onNotesChanged("Bait restock")
            assertEquals("BAIT", handle.get<String>("entryEditor.category"))

            val restored = EntryEditorViewModel(
                FakeTripEntryRepository(s),
                FakeTripRepository(s),
                FakeBusinessRepository(s),
                AuthMembershipProvider(FakeAuthRepository(s)),
                "t1",
                EntryType.EXPENSE,
                null,
                scope,
                handle,
            )
            val state = restored.state.value
            assertEquals("45.50", state.amountText)
            assertEquals(ExpenseCategory.BAIT, state.category)
            assertEquals("2026-12-20 09:00", state.dateTimeText)
            assertEquals("Bait restock", state.notes)
            assertFalse(state.isReadOnly)
            assertEquals("DZD", state.currencyCode)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun entryEditorRestoresCatchDraft() {
        val s = store()
        val handle = SavedStateHandle()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = EntryEditorViewModel(
                FakeTripEntryRepository(s),
                FakeTripRepository(s),
                FakeBusinessRepository(s),
                AuthMembershipProvider(FakeAuthRepository(s)),
                "t1",
                EntryType.CATCH,
                null,
                scope,
                handle,
            )
            vm.onSpeciesChanged("Sardine")
            vm.onWeightChanged("1500")
            vm.onQualityChanged("A")
            vm.onNotesChanged("Fresh")

            val restored = EntryEditorViewModel(
                FakeTripEntryRepository(s),
                FakeTripRepository(s),
                FakeBusinessRepository(s),
                AuthMembershipProvider(FakeAuthRepository(s)),
                "t1",
                EntryType.CATCH,
                null,
                scope,
                handle,
            )
            val state = restored.state.value
            assertEquals("Sardine", state.species)
            assertEquals("1500", state.weightText)
            assertEquals("A", state.qualityGrade)
            assertEquals("Fresh", state.notes)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun tripListRestoresFiltersSortAndVesselAcrossProcessRecreation() = runBlocking {
        val s = store(role = UserRole.OWNER)
        val handle = SavedStateHandle()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            val vm = TripListViewModel(
                FakeTripRepository(s),
                FakeVesselRepository(s),
                AuthMembershipProvider(FakeAuthRepository(s)),
                scope,
                handle,
            )
            vm.onSearchChanged("north")
            vm.onStatusSelected(TripStatus.DRAFT)
            vm.onDepartureFromChanged("2026-12-01")
            vm.onDepartureToChanged("2026-12-31")
            vm.onVesselSelected("v1")
            vm.onSortSelected(TripSort.DEPARTURE_OLDEST)

            val restored = TripListViewModel(
                FakeTripRepository(s),
                FakeVesselRepository(s),
                AuthMembershipProvider(FakeAuthRepository(s)),
                scope,
                handle,
            )
            val state = restored.state.first { !it.isLoading }
            assertEquals("north", state.search)
            assertEquals(TripStatus.DRAFT, state.status)
            assertEquals("2026-12-01", state.departureFromText)
            assertEquals("2026-12-31", state.departureToText)
            assertEquals("v1", state.vesselId)
            assertEquals(TripSort.DEPARTURE_OLDEST, state.sort)
            assertTrue(state.isFiltered)
        } finally {
            scope.cancel()
        }
    }
}
