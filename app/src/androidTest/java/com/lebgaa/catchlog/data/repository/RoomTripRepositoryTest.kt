package com.lebgaa.catchlog.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class RoomTripRepositoryTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        context.databaseList()
            .filter { it.startsWith(TEST_DB_PREFIX) }
            .forEach { context.deleteDatabase(it) }
    }

    private class TestMembershipProvider(
        initial: ActiveMembership?,
    ) : MembershipProvider {
        val state = MutableStateFlow(initial)
        override fun observeMembership(): Flow<ActiveMembership?> = state
        override suspend fun currentMembership(): ActiveMembership? = state.value
    }

    private fun membership(
        role: UserRole = UserRole.CAPTAIN,
        userId: String = "captain-1",
        businessId: String = "business-1",
    ) = ActiveMembership(userId = userId, businessId = businessId, role = role)

    private fun openMemoryDatabase(): CatchLogDatabase =
        Room.inMemoryDatabaseBuilder(context, CatchLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun openFileDatabase(name: String): CatchLogDatabase =
        Room.databaseBuilder(context, CatchLogDatabase::class.java, name)
            .allowMainThreadQueries()
            .build()

    private fun repository(
        db: CatchLogDatabase,
        provider: MembershipProvider,
        clock: () -> Long = { 1_000L },
        ids: () -> String = { "trip-1" },
    ) = RoomTripRepository(
        database = db,
        membershipProvider = provider,
        transactionRunner = RoomTransactionRunner(db),
        clock = clock,
        idGenerator = ids,
    )

    private fun profile(
        id: String = "captain-1",
        fullName: String = "Captain One",
        role: UserRole = UserRole.CAPTAIN,
        businessId: String = "business-1",
    ) = ProfileEntity(
        id = id,
        fullName = fullName,
        businessId = businessId,
        role = role,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
    )

    private fun vessel(
        id: String,
        businessId: String = "business-1",
        name: String = "Boat $id",
        deletedAt: Long? = null,
    ) = VesselEntity(
        id = id,
        businessId = businessId,
        name = name,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        deletedAt = deletedAt,
    )

    private fun tripEntity(
        id: String,
        businessId: String = "business-1",
        captainId: String = "captain-1",
        vesselId: String = "vessel-1",
        status: TripStatus = TripStatus.DRAFT,
        departureAt: Long = 1_000L,
        localUpdatedAt: Long = departureAt,
        generalArea: String? = null,
        notes: String? = null,
        deletedAt: Long? = null,
    ) = TripEntity(
        id = id,
        businessId = businessId,
        tripReference = "TR-19700101-${id.replace("-", "").take(6).uppercase().padEnd(6, 'X')}",
        vesselId = vesselId,
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = departureAt,
        generalArea = generalArea,
        notes = notes,
        createdAt = 1_000L,
        localUpdatedAt = localUpdatedAt,
        syncState = SyncState.CLEAN,
        deletedAt = deletedAt,
    )

    private fun catchEntity(id: String, tripId: String) = CatchEntryEntity(
        id = id,
        businessId = "business-1",
        tripId = tripId,
        species = "Sardine",
        weightGrams = 5_000L,
        createdAt = 2_100L,
        localUpdatedAt = 2_100L,
        syncState = SyncState.CLEAN,
    )

    private fun expenseEntity(id: String, tripId: String) = ExpenseEntity(
        id = id,
        businessId = "business-1",
        tripId = tripId,
        category = ExpenseCategory.FUEL,
        amountMinor = 1_000L,
        incurredAt = 2_200L,
        createdAt = 2_200L,
        localUpdatedAt = 2_200L,
        syncState = SyncState.CLEAN,
    )

    private fun saleEntity(id: String, tripId: String) = SaleEntity(
        id = id,
        businessId = "business-1",
        tripId = tripId,
        species = "Sardine",
        weightGrams = 4_000L,
        totalAmountMinor = 5_000L,
        soldAt = 2_500L,
        createdAt = 2_500L,
        localUpdatedAt = 2_500L,
        syncState = SyncState.CLEAN,
    )

    @Test
    fun captainCreatesDraftAndItSurvivesReopenThenUpdatesMetadata() = runBlocking {
        val name = "$TEST_DB_PREFIX-${UUID.randomUUID()}"
        val provider = TestMembershipProvider(membership())
        var now = 10_000L
        var db = openFileDatabase(name)
        try {
            db.profileDao().upsert(profile())
            db.vesselDao().upsert(vessel("vessel-1"))

            var repo = repository(
                db = db,
                provider = provider,
                clock = { now },
                ids = { "abcd1234-0000-0000-0000-000000000000" },
            )
            val created = (repo.createTrip(
                TripInput(
                    vesselId = "  vessel-1  ",
                    departureAt = 86_400_000L,
                    returnAt = 90_000_000L,
                    generalArea = "  North  ",
                    notes = "   ",
                ),
            ) as AppResult.Success).value

            assertEquals(TripStatus.DRAFT, created.status)
            assertEquals("captain-1", created.captainId)
            assertEquals("Captain One", created.captainNameSnapshot)
            assertEquals("TR-19700102-ABCD12", created.tripReference)
            assertEquals("business-1", created.businessId)
            assertEquals("North", created.generalArea)
            assertNull(created.notes)
            assertEquals(10_000L, created.createdAt)
            assertEquals(10_000L, created.localUpdatedAt)
            assertNull(created.remoteUpdatedAt)
            assertNull(created.submittedAt)
            assertNull(created.deletedAt)
            assertEquals(SyncState.PENDING, created.syncState)
            assertNull(created.lastSyncError)

            db.close()
            db = openFileDatabase(name)
            now = 20_000L
            repo = repository(
                db = db,
                provider = provider,
                clock = { now },
                ids = { "unused" },
            )
            assertEquals(created.id, repo.observeTrip(created.id).first()?.id)
            assertEquals(listOf(created.id), repo.observeTrips().first().map { it.id })

            val updated = (repo.updateTrip(
                created.id,
                TripInput("vessel-1", 86_400_000L, 100_000_000L, "  South  ", " calm "),
            ) as AppResult.Success).value
            assertEquals("South", updated.generalArea)
            assertEquals("calm", updated.notes)
            assertEquals(100_000_000L, updated.returnAt)
            assertEquals(created.tripReference, updated.tripReference)
            assertEquals(created.captainId, updated.captainId)
            assertEquals(created.captainNameSnapshot, updated.captainNameSnapshot)
            assertEquals(created.businessId, updated.businessId)
            assertEquals(10_000L, updated.createdAt)
            assertEquals(20_000L, updated.localUpdatedAt)
            assertEquals(SyncState.PENDING, updated.syncState)
        } finally {
            if (db.isOpen) db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun ownersReadOnlyAndAnotherCaptainGetsNotFound() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            db.profileDao().upsert(profile())
            db.vesselDao().upsert(vessel("vessel-1"))
            val repo = repository(db, provider, ids = { "trip-1" })
            val trip = (repo.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Success).value

            provider.state.value = membership(role = UserRole.OWNER, userId = "owner-1")
            assertEquals(listOf(trip.id), repo.observeTrips().first().map { it.id })
            assertEquals(trip.id, repo.observeTrip(trip.id).first()?.id)
            assertEquals(
                AppError.PermissionDenied,
                (repo.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.PermissionDenied,
                (repo.updateTrip(trip.id, TripInput("vessel-1", 10_000L, null, "X", null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.PermissionDenied,
                (repo.deleteDraftTrip(trip.id) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.PermissionDenied,
                (repo.startTrip(trip.id) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.PermissionDenied,
                (repo.submitTrip(trip.id) as AppResult.Failure).error,
            )

            provider.state.value = membership(userId = "captain-2")
            assertTrue(repo.observeTrips().first().isEmpty())
            assertNull(repo.observeTrip(trip.id).first())
            assertEquals(AppError.NotFound, (repo.updateTrip(trip.id, TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.deleteDraftTrip(trip.id) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.startTrip(trip.id) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.submitTrip(trip.id) as AppResult.Failure).error)

            provider.state.value = null
            assertTrue(repo.observeTrips().first().isEmpty())
            assertNull(repo.observeTrip(trip.id).first())
            assertEquals(
                AppError.AuthenticationRequired,
                (repo.updateTrip(trip.id, TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Failure).error,
            )

            provider.state.value = membership()
            val unchanged = repo.observeTrip(trip.id).first()
            assertEquals("vessel-1", unchanged?.vesselId)
            assertEquals(TripStatus.DRAFT, unchanged?.status)
            assertNull(unchanged?.deletedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun querySupportsSearchFiltersSortingAndBusinessCaptainScope() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.vesselDao().upsert(vessel("vessel-1", name = "Boat One"))
            db.vesselDao().upsert(vessel("vessel-2", name = "Boat Two"))
            db.vesselDao().upsert(vessel("vessel-3", businessId = "business-2", name = "Other Boat"))
            db.tripDao().upsert(
                tripEntity("trip-1", vesselId = "vessel-1", departureAt = 1_000L, localUpdatedAt = 5_000L, generalArea = "North", notes = "calm tide"),
            )
            db.tripDao().upsert(
                tripEntity("trip-2", vesselId = "vessel-2", status = TripStatus.ACTIVE, departureAt = 3_000L, localUpdatedAt = 4_000L, generalArea = "South"),
            )
            db.tripDao().upsert(
                tripEntity("trip-3", captainId = "captain-2", vesselId = "vessel-1", departureAt = 2_000L, localUpdatedAt = 3_000L, generalArea = "North", notes = "other"),
            )
            db.tripDao().upsert(
                tripEntity("trip-4", businessId = "business-2", vesselId = "vessel-3", departureAt = 4_000L, localUpdatedAt = 6_000L, generalArea = "West"),
            )
            db.tripDao().upsert(
                tripEntity("trip-5", vesselId = "vessel-1", departureAt = 1_500L, localUpdatedAt = 7_000L, generalArea = "North", deletedAt = 50L),
            )

            val provider = TestMembershipProvider(membership(role = UserRole.OWNER, userId = "owner-1"))
            val repo = repository(db, provider)

            assertEquals(listOf("trip-2", "trip-3", "trip-1"), repo.observeTrips().first().map { it.id })
            assertEquals(
                listOf("trip-2"),
                repo.observeTrips(TripQuery(status = TripStatus.ACTIVE)).first().map { it.id },
            )
            assertEquals(
                listOf("trip-3", "trip-1"),
                repo.observeTrips(TripQuery(vesselId = "vessel-1")).first().map { it.id },
            )
            assertEquals(
                listOf("trip-3"),
                repo.observeTrips(TripQuery(departureFrom = 1_500L, departureTo = 2_500L)).first().map { it.id },
            )
            assertEquals(
                listOf("trip-3", "trip-1"),
                repo.observeTrips(TripQuery(search = "  nOrTh ")).first().map { it.id },
            )
            assertEquals(
                listOf("trip-2"),
                repo.observeTrips(TripQuery(search = "boat two")).first().map { it.id },
            )
            assertEquals(
                listOf("trip-1"),
                repo.observeTrips(TripQuery(search = "calm")).first().map { it.id },
            )
            assertEquals(
                listOf("trip-1", "trip-2", "trip-3"),
                repo.observeTrips(TripQuery(sort = TripSort.RECENTLY_UPDATED)).first().map { it.id },
            )
            assertEquals(
                listOf("trip-1", "trip-3", "trip-2"),
                repo.observeTrips(TripQuery(sort = TripSort.DEPARTURE_OLDEST)).first().map { it.id },
            )
            assertEquals(
                listOf("trip-1", "trip-3"),
                repo.observeTrips(TripQuery(search = "north", sort = TripSort.DEPARTURE_OLDEST)).first().map { it.id },
            )

            provider.state.value = membership(userId = "captain-1")
            assertEquals(listOf("trip-2", "trip-1"), repo.observeTrips().first().map { it.id })
            assertEquals(
                listOf("trip-1"),
                repo.observeTrips(TripQuery(status = TripStatus.DRAFT)).first().map { it.id },
            )
            assertEquals(
                listOf("trip-1"),
                repo.observeTrips(TripQuery(search = "north")).first().map { it.id },
            )

            provider.state.value = membership(role = UserRole.OWNER, userId = "owner-2", businessId = "business-2")
            assertEquals(listOf("trip-4"), repo.observeTrips().first().map { it.id })
        } finally {
            db.close()
        }
    }

    @Test
    fun startAndSubmitLifecycleEnforcesValidationAndIdempotence() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            db.profileDao().upsert(profile())
            db.vesselDao().upsert(vessel("vessel-1"))
            var now = 1_000L
            val ids = AtomicInteger(0)
            val repo = repository(db, provider, clock = { now }, ids = { "trip-${ids.incrementAndGet()}" })
            val trip = (repo.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Success).value

            now = 2_000L
            val active = (repo.startTrip(trip.id) as AppResult.Success).value
            assertEquals(TripStatus.ACTIVE, active.status)
            assertEquals(2_000L, active.localUpdatedAt)
            assertEquals(SyncState.PENDING, active.syncState)
            assertEquals(
                AppError.InvalidTripState(TripStatus.ACTIVE, TripOperation.START_TRIP),
                (repo.startTrip(trip.id) as AppResult.Failure).error,
            )

            val emptySubmission = repo.submitTrip(trip.id) as AppResult.Failure
            assertEquals(
                AppError.Validation(
                    listOf(
                        FieldError("catches", ValidationCode.REQUIRED),
                        FieldError("sales", ValidationCode.REQUIRED),
                    ),
                ),
                emptySubmission.error,
            )
            assertEquals(TripStatus.ACTIVE, db.tripDao().getById(trip.id)?.status)
            assertEquals(2_000L, db.tripDao().getById(trip.id)?.localUpdatedAt)

            db.catchEntryDao().upsert(catchEntity("catch-1", trip.id))
            now = 3_000L
            assertEquals(
                AppError.Validation(listOf(FieldError("sales", ValidationCode.REQUIRED))),
                (repo.submitTrip(trip.id) as AppResult.Failure).error,
            )

            db.saleDao().upsert(saleEntity("sale-1", trip.id))
            val submitted = (repo.submitTrip(trip.id) as AppResult.Success).value
            assertEquals(TripStatus.SUBMITTED, submitted.status)
            assertEquals(3_000L, submitted.submittedAt)
            assertEquals(3_000L, submitted.localUpdatedAt)
            assertEquals(SyncState.PENDING, submitted.syncState)

            now = 4_000L
            val repeated = (repo.submitTrip(trip.id) as AppResult.Success).value
            assertEquals(3_000L, repeated.submittedAt)
            assertEquals(3_000L, repeated.localUpdatedAt)
            assertEquals(TripStatus.SUBMITTED, repeated.status)

            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_TRIP),
                (repo.updateTrip(trip.id, TripInput("vessel-1", 10_000L, null, "X", null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.START_TRIP),
                (repo.startTrip(trip.id) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.DELETE_TRIP),
                (repo.deleteDraftTrip(trip.id) as AppResult.Failure).error,
            )

            provider.state.value = membership(role = UserRole.OWNER, userId = "owner-1")
            assertEquals(TripStatus.SUBMITTED, repo.observeTrip(trip.id).first()?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun invalidVesselsAndCorruptedStoredTripAreRejectedOnStart() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            db.profileDao().upsert(profile())
            db.vesselDao().upsert(vessel("vessel-1"))
            db.vesselDao().upsert(vessel("vessel-2", businessId = "business-2"))
            db.vesselDao().upsert(vessel("vessel-deleted", deletedAt = 50L))
            val repo = repository(db, provider, ids = { "trip-1" })

            assertEquals(
                AppError.Validation(listOf(FieldError("vesselId", ValidationCode.INVALID_FORMAT))),
                (repo.createTrip(TripInput("missing-vessel", 10_000L, null, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Validation(listOf(FieldError("vesselId", ValidationCode.INVALID_FORMAT))),
                (repo.createTrip(TripInput("vessel-2", 10_000L, null, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Validation(listOf(FieldError("vesselId", ValidationCode.INVALID_FORMAT))),
                (repo.createTrip(TripInput("vessel-deleted", 10_000L, null, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Validation(listOf(FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE))),
                (repo.createTrip(TripInput("vessel-1", 10_000L, 5_000L, null, null)) as AppResult.Failure).error,
            )
            assertTrue(repo.observeTrips().first().isEmpty())

            val trip = (repo.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Success).value
            db.vesselDao().upsert(vessel("vessel-1").copy(deletedAt = 123L))
            assertEquals(
                AppError.Validation(listOf(FieldError("vesselId", ValidationCode.INVALID_FORMAT))),
                (repo.startTrip(trip.id) as AppResult.Failure).error,
            )

            db.vesselDao().upsert(vessel("vessel-1"))
            val raw = db.tripDao().getById(trip.id)!!
            db.tripDao().upsert(raw.copy(returnAt = 5_000L))
            assertEquals(
                AppError.Validation(listOf(FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE))),
                (repo.startTrip(trip.id) as AppResult.Failure).error,
            )
            assertEquals(TripStatus.DRAFT, db.tripDao().getById(trip.id)?.status)
        } finally {
            db.close()
        }
    }

    @Test
    fun deletingDraftTombstonesTripAndChildrenAndRejectsActiveTrip() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            db.profileDao().upsert(profile())
            db.vesselDao().upsert(vessel("vessel-1"))
            var now = 1_000L
            val ids = AtomicInteger(0)
            val repo = repository(db, provider, clock = { now }, ids = { "trip-${ids.incrementAndGet()}" })

            val draft = (repo.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Success).value
            db.catchEntryDao().upsert(catchEntity("catch-1", draft.id))
            db.expenseDao().upsert(expenseEntity("expense-1", draft.id))
            db.saleDao().upsert(saleEntity("sale-1", draft.id))

            now = 5_000L
            assertTrue(repo.deleteDraftTrip(draft.id) is AppResult.Success)
            assertNull(repo.observeTrip(draft.id).first())

            val deletedTrip = db.tripDao().getById(draft.id)!!
            assertEquals(5_000L, deletedTrip.deletedAt)
            assertEquals(5_000L, deletedTrip.localUpdatedAt)
            assertEquals(SyncState.PENDING, deletedTrip.syncState)
            assertNull(deletedTrip.lastSyncError)

            val deletedCatch = db.catchEntryDao().getById("catch-1")!!
            val deletedExpense = db.expenseDao().getById("expense-1")!!
            val deletedSale = db.saleDao().getById("sale-1")!!
            listOf(
                Triple(deletedCatch.deletedAt, deletedCatch.localUpdatedAt, deletedCatch.syncState),
                Triple(deletedExpense.deletedAt, deletedExpense.localUpdatedAt, deletedExpense.syncState),
                Triple(deletedSale.deletedAt, deletedSale.localUpdatedAt, deletedSale.syncState),
            ).forEach { (deletedAt, localUpdatedAt, syncState) ->
                assertEquals(5_000L, deletedAt)
                assertEquals(5_000L, localUpdatedAt)
                assertEquals(SyncState.PENDING, syncState)
            }
            assertTrue(db.catchEntryDao().getActiveByTrip(draft.id).isEmpty())
            assertTrue(db.expenseDao().getActiveByTrip(draft.id).isEmpty())
            assertTrue(db.saleDao().getActiveByTrip(draft.id).isEmpty())

            val activeTrip = (repo.createTrip(TripInput("vessel-1", 20_000L, null, null, null)) as AppResult.Success).value
            now = 6_000L
            assertTrue(repo.startTrip(activeTrip.id) is AppResult.Success)
            assertEquals(
                AppError.InvalidTripState(TripStatus.ACTIVE, TripOperation.DELETE_TRIP),
                (repo.deleteDraftTrip(activeTrip.id) as AppResult.Failure).error,
            )
            assertNull(db.tripDao().getById(activeTrip.id)?.deletedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun failedDraftDeleteRollsBackTripAndChildren() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            db.profileDao().upsert(profile())
            db.vesselDao().upsert(vessel("vessel-1"))
            val repo = repository(db, provider, clock = { 1_000L }, ids = { "trip-1" })
            val draft = (repo.createTrip(TripInput("vessel-1", 10_000L, null, null, null)) as AppResult.Success).value
            db.catchEntryDao().upsert(catchEntity("catch-1", draft.id))

            val failingRepo = repository(
                db = db,
                provider = provider,
                clock = { error("forced delete failure") },
                ids = { "unused" },
            )
            assertEquals(
                AppError.Unexpected,
                (failingRepo.deleteDraftTrip(draft.id) as AppResult.Failure).error,
            )

            val untouchedTrip = db.tripDao().getById(draft.id)
            assertNotNull(untouchedTrip)
            assertNull(untouchedTrip?.deletedAt)
            assertEquals(SyncState.PENDING, untouchedTrip?.syncState)
            val untouchedCatch = db.catchEntryDao().getById("catch-1")
            assertNull(untouchedCatch?.deletedAt)
            assertEquals(1, db.catchEntryDao().getActiveByTrip(draft.id).size)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-trip-test-"
    }
}
