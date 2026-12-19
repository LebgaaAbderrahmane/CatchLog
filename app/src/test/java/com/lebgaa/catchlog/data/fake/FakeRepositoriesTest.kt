package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class FakeRepositoriesTest {
    private val now = 1_000L

    private fun newStore(
        role: UserRole,
        initialTrips: List<Trip> = emptyList(),
        online: Boolean = true,
    ): FakeCatchLogStore {
        val ids = AtomicInteger(0)
        val userId = if (role == UserRole.OWNER) "owner-1" else "captain-1"
        val business = Business("business-1", "owner-1", "Demo", "DZD", now, now, now, SyncState.CLEAN, null)
        val profile = UserProfile(
            id = userId,
            fullName = if (role == UserRole.OWNER) "Owner One" else "Captain One",
            phone = null,
            businessId = "business-1",
            role = role,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )
        val vessel = Vessel(
            id = "vessel-1",
            businessId = "business-1",
            name = "Boat One",
            registrationNumber = null,
            notes = null,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = now,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            deletedAt = null,
        )
        return FakeCatchLogStore(
            clock = { now },
            idFactory = { "generated-${ids.incrementAndGet()}" },
            initialSession = SessionState.Authenticated(userId, "user@example.com"),
            initialProfile = profile,
            initialBusiness = business,
            initialVessels = listOf(vessel),
            initialTrips = initialTrips,
            isOnline = online,
        )
    }

    private fun tripFixture(): Trip = Trip(
        id = "trip-existing",
        businessId = "business-1",
        tripReference = "TR-19700101-EXIST1",
        vesselId = "vessel-1",
        captainId = "captain-1",
        captainNameSnapshot = "Captain One",
        status = TripStatus.DRAFT,
        departureAt = now,
        returnAt = null,
        generalArea = null,
        notes = null,
        submittedAt = null,
        createdAt = now,
        localUpdatedAt = now,
        remoteUpdatedAt = null,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    @Test
    fun ownerCreatesVesselsButCannotCreateTrips() = runBlocking {
        val store = newStore(UserRole.OWNER)
        val vessels = FakeVesselRepository(store)
        val trips = FakeTripRepository(store)

        val profile = FakeAuthRepository(store).observeProfile().first()
        assertEquals(UserRole.OWNER, profile?.role)
        assertEquals("DZD", FakeBusinessRepository(store).observeBusiness().first()?.currencyCode)

        val created = vessels.createVessel(VesselInput("Boat Two", null, null))
        assertTrue(created is AppResult.Success)
        val duplicate = vessels.createVessel(VesselInput(" boat one ", null, null))
        assertEquals(
            AppError.Validation(listOf(com.lebgaa.catchlog.domain.result.FieldError("name", ValidationCode.DUPLICATE_NAME))),
            (duplicate as AppResult.Failure).error,
        )

        assertEquals(2, vessels.observeVessels().first().size)
        assertTrue(vessels.deleteVessel("vessel-1") is AppResult.Success)
        assertEquals(listOf("Boat Two"), vessels.observeVessels().first().map { it.name })

        val createTrip = trips.createTrip(TripInput("vessel-1", 2_000L, null, null, null))
        assertEquals(AppError.PermissionDenied, (createTrip as AppResult.Failure).error)
    }

    @Test
    fun captainCreatesTripEntriesSummarizesAndSubmits() = runBlocking {
        val store = newStore(UserRole.CAPTAIN)
        val trips = FakeTripRepository(store)
        val entries = FakeTripEntryRepository(store)
        val reports = FakeReportRepository(store)

        val trip = (trips.createTrip(TripInput("vessel-1", 10_000L, 20_000L, "North", "Trip")) as AppResult.Success).value
        assertEquals(TripStatus.DRAFT, trip.status)
        assertEquals("captain-1", trip.captainId)
        assertTrue(trip.tripReference.startsWith("TR-19700101-"))

        val active = (trips.startTrip(trip.id) as AppResult.Success).value
        assertEquals(TripStatus.ACTIVE, active.status)

        assertTrue(entries.addCatch(trip.id, CatchInput("Sardine", 5_000L, "A", null)) is AppResult.Success)
        assertTrue(entries.addExpense(trip.id, ExpenseInput(ExpenseCategory.FUEL, 1_000L, null, 11_000L)) is AppResult.Success)
        assertTrue(entries.addSale(trip.id, SaleInput("Sardine", 4_000L, "Buyer", 5_000L, 21_000L)) is AppResult.Success)

        val summary = reports.observeTripSummary(trip.id).first()
        assertEquals(5_000L, summary.totalRevenueMinor)
        assertEquals(1_000L, summary.totalOperatingCostMinor)
        assertEquals(4_000L, summary.estimatedResultMinor)
        assertEquals(1, summary.catchCount)
        assertEquals(1, summary.expenseCount)
        assertEquals(1, summary.saleCount)
        assertEquals(5_000L, summary.totalCatchWeightGrams)

        val submitted = (trips.submitTrip(trip.id) as AppResult.Success).value
        assertEquals(TripStatus.SUBMITTED, submitted.status)
        assertNotNull(submitted.submittedAt)
        assertEquals(submitted, (trips.submitTrip(trip.id) as AppResult.Success).value)

        val lateCatch = entries.addCatch(trip.id, CatchInput("Tuna", 1_000L, null, null))
        assertEquals(
            AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.ADD_CATCH),
            (lateCatch as AppResult.Failure).error,
        )
        val readable = entries.observeEntries(trip.id).first()
        assertEquals(1, readable.catches.size)
        assertEquals(1, readable.expenses.size)
        assertEquals(1, readable.sales.size)
    }

    @Test
    fun captainCannotWriteVesselsAndReferencedVesselDeleteIsBlocked() = runBlocking {
        val captainStore = newStore(UserRole.CAPTAIN)
        val captainVessels = FakeVesselRepository(captainStore)
        assertEquals(
            AppError.PermissionDenied,
            (captainVessels.createVessel(VesselInput("Other Boat", null, null)) as AppResult.Failure).error,
        )

        val ownerStore = newStore(UserRole.OWNER, initialTrips = listOf(tripFixture()))
        val ownerVessels = FakeVesselRepository(ownerStore)
        assertEquals(AppError.VesselInUse, (ownerVessels.deleteVessel("vessel-1") as AppResult.Failure).error)
        assertEquals(1, ownerVessels.observeVessels().first().size)
    }

    @Test
    fun syncMarksPendingRecordsCleanAndOfflineSyncKeepsWorkPending() = runBlocking {
        val store = newStore(UserRole.CAPTAIN)
        val trips = FakeTripRepository(store)
        val sync = FakeSyncRepository(store)

        val trip = (trips.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Success).value
        assertTrue(sync.observeSyncStatus().first().pendingCount > 0)
        store.isOnline = false
        assertEquals(AppError.NetworkRequired, (sync.syncNow() as AppResult.Failure).error)
        assertTrue(sync.observeSyncStatus().first().pendingCount > 0)

        store.isOnline = true
        val summary = (sync.syncNow() as AppResult.Success).value
        assertEquals(0, summary.pendingCount)
        val synced = trips.observeTrip(trip.id).first()
        assertEquals(SyncState.CLEAN, synced?.syncState)
        assertNotNull(synced?.remoteUpdatedAt)
        assertEquals(0, sync.observeSyncStatus().first().pendingCount)
    }
}
