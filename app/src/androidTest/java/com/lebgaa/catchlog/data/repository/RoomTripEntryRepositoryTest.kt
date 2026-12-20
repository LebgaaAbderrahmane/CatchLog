package com.lebgaa.catchlog.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripEntries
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

@RunWith(AndroidJUnit4::class)
class RoomTripEntryRepositoryTest {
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

    private fun repository(
        db: CatchLogDatabase,
        provider: MembershipProvider,
        clock: () -> Long = { 1_000L },
        ids: () -> String = { "id-1" },
    ) = RoomTripEntryRepository(
        database = db,
        membershipProvider = provider,
        transactionRunner = RoomTransactionRunner(db),
        clock = clock,
        idGenerator = ids,
    )

    private fun vessel(
        id: String = "vessel-1",
        businessId: String = "business-1",
    ) = VesselEntity(
        id = id,
        businessId = businessId,
        name = "Boat One",
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
    )

    private fun tripEntity(
        id: String = "trip-1",
        businessId: String = "business-1",
        captainId: String? = "captain-1",
        vesselId: String = "vessel-1",
        status: TripStatus = TripStatus.DRAFT,
        submittedAt: Long? = null,
        deletedAt: Long? = null,
    ) = TripEntity(
        id = id,
        businessId = businessId,
        tripReference = "TR-19700101-${id.replace("-", "").take(6).uppercase().padEnd(6, 'X')}",
        vesselId = vesselId,
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = 10_000L,
        submittedAt = submittedAt,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        syncState = SyncState.CLEAN,
        deletedAt = deletedAt,
    )

    private suspend fun seedTrip(
        db: CatchLogDatabase,
        trip: TripEntity = tripEntity(),
    ) {
        db.vesselDao().upsert(vessel(id = trip.vesselId, businessId = trip.businessId))
        db.tripDao().upsert(trip)
    }

    private fun catchEntity(
        id: String = "catch-raw",
        businessId: String = "business-1",
        tripId: String = "trip-1",
    ) = CatchEntryEntity(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = "Sardine",
        weightGrams = 1_000L,
        createdAt = 500L,
        localUpdatedAt = 500L,
        syncState = SyncState.CLEAN,
    )

    @Test
    fun captainAddsUpdatesAndDeletesEntriesOfflineWithPendingSyncMetadata() = runBlocking {
        val db = openMemoryDatabase()
        try {
            seedTrip(db)
            val provider = TestMembershipProvider(membership())
            var now = 1_000L
            var nextId = 0
            val repo = repository(db, provider, clock = { now }, ids = { "entry-${++nextId}" })

            val catch = (repo.addCatch(
                "trip-1",
                CatchInput(
                    species = "  Sardine  ",
                    weightGrams = 5_000L,
                    qualityGrade = "  A  ",
                    notes = "   ",
                ),
            ) as AppResult.Success).value
            assertEquals("entry-1", catch.id)
            assertEquals("business-1", catch.businessId)
            assertEquals("trip-1", catch.tripId)
            assertEquals("Sardine", catch.species)
            assertEquals("A", catch.qualityGrade)
            assertNull(catch.notes)
            assertEquals(1_000L, catch.createdAt)
            assertEquals(1_000L, catch.localUpdatedAt)
            assertNull(catch.remoteUpdatedAt)
            assertEquals(SyncState.PENDING, catch.syncState)
            assertNull(catch.lastSyncError)
            assertNull(catch.deletedAt)

            now = 2_000L
            val expense = (repo.addExpense(
                "trip-1",
                ExpenseInput(ExpenseCategory.BAIT, 2_500L, "  ", 2_400L),
            ) as AppResult.Success).value
            assertEquals("entry-2", expense.id)
            assertEquals(ExpenseCategory.BAIT, expense.category)
            assertEquals(2_500L, expense.amountMinor)
            assertNull(expense.note)
            assertEquals(2_400L, expense.incurredAt)
            assertEquals(SyncState.PENDING, expense.syncState)

            now = 3_000L
            val sale = (repo.addSale(
                "trip-1",
                SaleInput("  Tuna ", 8_000L, "  Port Market ", 9_900L, 2_900L),
            ) as AppResult.Success).value
            assertEquals("entry-3", sale.id)
            assertEquals("Tuna", sale.species)
            assertEquals("Port Market", sale.buyerName)
            assertEquals(9_900L, sale.totalAmountMinor)
            assertEquals(2_900L, sale.soldAt)
            assertEquals(SyncState.PENDING, sale.syncState)

            val initialEntries = repo.observeEntries("trip-1").first()
            assertEquals(listOf(catch.id), initialEntries.catches.map { it.id })
            assertEquals(listOf(expense.id), initialEntries.expenses.map { it.id })
            assertEquals(listOf(sale.id), initialEntries.sales.map { it.id })

            // A previously acknowledged remote timestamp must survive local edits.
            db.catchEntryDao().upsert(
                db.catchEntryDao().getById(catch.id)!!.copy(remoteUpdatedAt = 555L),
            )
            now = 4_000L
            val updatedCatch = (repo.updateCatch(
                catch.id,
                CatchInput("  Tuna ", 7_000L, " B ", " fresh "),
            ) as AppResult.Success).value
            assertEquals(catch.id, updatedCatch.id)
            assertEquals(catch.businessId, updatedCatch.businessId)
            assertEquals(catch.tripId, updatedCatch.tripId)
            assertEquals(catch.createdAt, updatedCatch.createdAt)
            assertEquals(555L, updatedCatch.remoteUpdatedAt)
            assertEquals("Tuna", updatedCatch.species)
            assertEquals(7_000L, updatedCatch.weightGrams)
            assertEquals("B", updatedCatch.qualityGrade)
            assertEquals("fresh", updatedCatch.notes)
            assertEquals(4_000L, updatedCatch.localUpdatedAt)
            assertEquals(SyncState.PENDING, updatedCatch.syncState)
            assertNull(updatedCatch.lastSyncError)

            now = 5_000L
            val updatedExpense = (repo.updateExpense(
                expense.id,
                ExpenseInput(ExpenseCategory.FUEL, 3_000L, "  diesel ", 2_500L),
            ) as AppResult.Success).value
            assertEquals(expense.id, updatedExpense.id)
            assertEquals(expense.createdAt, updatedExpense.createdAt)
            assertEquals(ExpenseCategory.FUEL, updatedExpense.category)
            assertEquals(3_000L, updatedExpense.amountMinor)
            assertEquals("diesel", updatedExpense.note)
            assertEquals(5_000L, updatedExpense.localUpdatedAt)
            assertEquals(SyncState.PENDING, updatedExpense.syncState)

            now = 6_000L
            val updatedSale = (repo.updateSale(
                sale.id,
                SaleInput("Tuna", 8_500L, "   ", 10_000L, 5_500L),
            ) as AppResult.Success).value
            assertEquals(sale.id, updatedSale.id)
            assertEquals(sale.createdAt, updatedSale.createdAt)
            assertNull(updatedSale.buyerName)
            assertEquals(8_500L, updatedSale.weightGrams)
            assertEquals(10_000L, updatedSale.totalAmountMinor)
            assertEquals(5_500L, updatedSale.soldAt)
            assertEquals(6_000L, updatedSale.localUpdatedAt)
            assertEquals(SyncState.PENDING, updatedSale.syncState)

            now = 7_000L
            assertTrue(repo.deleteCatch(catch.id) is AppResult.Success)
            now = 8_000L
            assertTrue(repo.deleteExpense(expense.id) is AppResult.Success)
            now = 9_000L
            assertTrue(repo.deleteSale(sale.id) is AppResult.Success)

            val tombstones = repo.observeEntries("trip-1").first()
            assertEquals(TripEntries(), tombstones)
            val rawCatch = db.catchEntryDao().getById(catch.id)
            assertNotNull(rawCatch)
            assertEquals(7_000L, rawCatch?.deletedAt)
            assertEquals(7_000L, rawCatch?.localUpdatedAt)
            assertEquals(SyncState.PENDING, rawCatch?.syncState)
            assertEquals(555L, rawCatch?.remoteUpdatedAt)
            assertEquals(8_000L, db.expenseDao().getById(expense.id)?.deletedAt)
            assertEquals(9_000L, db.saleDao().getById(sale.id)?.deletedAt)

            // Repeating update/delete on tombstoned entries is NotFound, not an extra mutation.
            assertEquals(
                AppError.NotFound,
                (repo.updateCatch(catch.id, CatchInput("Tuna", 1L, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.NotFound,
                (repo.deleteExpense(expense.id) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.NotFound,
                (repo.deleteSale(sale.id) as AppResult.Failure).error,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun ownerReadsEntriesButIsDeniedWritesAndOtherScopeGetsNotFoundOrEmpty() = runBlocking {
        val db = openMemoryDatabase()
        try {
            seedTrip(db)
            val provider = TestMembershipProvider(membership())
            var now = 1_000L
            var nextId = 0
            val repo = repository(db, provider, clock = { now }, ids = { "entry-${++nextId}" })
            val catch = (repo.addCatch("trip-1", CatchInput("Sardine", 1_000L, null, null)) as AppResult.Success).value
            now = 2_000L
            val expense = (repo.addExpense("trip-1", ExpenseInput(ExpenseCategory.ICE, 500L, null, 1_500L)) as AppResult.Success).value
            now = 3_000L
            val sale = (repo.addSale("trip-1", SaleInput("Sardine", 1_000L, null, 2_000L, 2_500L)) as AppResult.Success).value

            provider.state.value = membership(role = UserRole.OWNER, userId = "owner-1")
            val ownerEntries = repo.observeEntries("trip-1").first()
            assertEquals(listOf(catch.id), ownerEntries.catches.map { it.id })
            assertEquals(listOf(expense.id), ownerEntries.expenses.map { it.id })
            assertEquals(listOf(sale.id), ownerEntries.sales.map { it.id })

            val validCatch = CatchInput("Tuna", 2_000L, null, null)
            val validExpense = ExpenseInput(ExpenseCategory.FUEL, 1_000L, null, 1_000L)
            val validSale = SaleInput("Tuna", 2_000L, null, 3_000L, 1_000L)
            assertEquals(AppError.PermissionDenied, (repo.addCatch("trip-1", validCatch) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.updateCatch(catch.id, validCatch) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.deleteCatch(catch.id) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.addExpense("trip-1", validExpense) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.updateExpense(expense.id, validExpense) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.deleteExpense(expense.id) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.addSale("trip-1", validSale) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.updateSale(sale.id, validSale) as AppResult.Failure).error)
            assertEquals(AppError.PermissionDenied, (repo.deleteSale(sale.id) as AppResult.Failure).error)

            provider.state.value = membership(userId = "captain-2")
            assertEquals(TripEntries(), repo.observeEntries("trip-1").first())
            assertEquals(AppError.NotFound, (repo.addCatch("trip-1", validCatch) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.updateCatch(catch.id, validCatch) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.deleteCatch(catch.id) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.addExpense("trip-1", validExpense) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.updateExpense(expense.id, validExpense) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.deleteExpense(expense.id) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.addSale("trip-1", validSale) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.updateSale(sale.id, validSale) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.deleteSale(sale.id) as AppResult.Failure).error)

            provider.state.value = membership(userId = "captain-1", businessId = "business-2")
            assertEquals(TripEntries(), repo.observeEntries("trip-1").first())
            assertEquals(AppError.NotFound, (repo.addCatch("trip-1", validCatch) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.updateSale(sale.id, validSale) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.deleteExpense(expense.id) as AppResult.Failure).error)

            provider.state.value = null
            assertEquals(TripEntries(), repo.observeEntries("trip-1").first())
            assertEquals(AppError.AuthenticationRequired, (repo.addCatch("trip-1", validCatch) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.updateCatch(catch.id, validCatch) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.deleteCatch(catch.id) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.addExpense("trip-1", validExpense) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.updateExpense(expense.id, validExpense) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.deleteExpense(expense.id) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.addSale("trip-1", validSale) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.updateSale(sale.id, validSale) as AppResult.Failure).error)
            assertEquals(AppError.AuthenticationRequired, (repo.deleteSale(sale.id) as AppResult.Failure).error)

            provider.state.value = membership()
            val intact = repo.observeEntries("trip-1").first()
            assertEquals(1, intact.catches.size)
            assertEquals(1, intact.expenses.size)
            assertEquals(1, intact.sales.size)
            assertEquals("Sardine", intact.catches.single().species)
            assertNull(db.catchEntryDao().getById(catch.id)?.deletedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun submittedTripsRejectAllMutationsWhileStateErrorsWinOverValidation() = runBlocking {
        val db = openMemoryDatabase()
        try {
            seedTrip(db)
            val provider = TestMembershipProvider(membership())
            var now = 1_000L
            var nextId = 0
            val repo = repository(db, provider, clock = { now }, ids = { "entry-${++nextId}" })
            val catch = (repo.addCatch("trip-1", CatchInput("Sardine", 1_000L, null, null)) as AppResult.Success).value
            now = 2_000L
            val expense = (repo.addExpense("trip-1", ExpenseInput(ExpenseCategory.ICE, 500L, null, 1_500L)) as AppResult.Success).value
            now = 3_000L
            val sale = (repo.addSale("trip-1", SaleInput("Sardine", 1_000L, null, 2_000L, 2_500L)) as AppResult.Success).value

            db.tripDao().upsert(
                db.tripDao().getById("trip-1")!!.copy(
                    status = TripStatus.SUBMITTED,
                    submittedAt = 4_000L,
                ),
            )

            assertEquals(1, repo.observeEntries("trip-1").first().catches.size)
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.ADD_CATCH),
                (repo.addCatch("trip-1", CatchInput("", 0L, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_CATCH),
                (repo.updateCatch(catch.id, CatchInput("Tuna", 1L, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.DELETE_CATCH),
                (repo.deleteCatch(catch.id) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.ADD_EXPENSE),
                (repo.addExpense("trip-1", ExpenseInput(ExpenseCategory.FUEL, 0L, null, 0L)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_EXPENSE),
                (repo.updateExpense(expense.id, ExpenseInput(ExpenseCategory.FUEL, 1L, null, 1L)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.DELETE_EXPENSE),
                (repo.deleteExpense(expense.id) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.ADD_SALE),
                (repo.addSale("trip-1", SaleInput("", 0L, null, 0L, 0L)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_SALE),
                (repo.updateSale(sale.id, SaleInput("Tuna", 1L, null, 1L, 1L)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.DELETE_SALE),
                (repo.deleteSale(sale.id) as AppResult.Failure).error,
            )

            val unchanged = repo.observeEntries("trip-1").first()
            assertEquals(catch.id, unchanged.catches.single().id)
            assertEquals("Sardine", unchanged.catches.single().species)
            assertEquals(expense.id, unchanged.expenses.single().id)
            assertEquals(sale.id, unchanged.sales.single().id)

            provider.state.value = membership(role = UserRole.OWNER, userId = "owner-1")
            assertEquals(
                AppError.PermissionDenied,
                (repo.addCatch("trip-1", CatchInput("Tuna", 1L, null, null)) as AppResult.Failure).error,
            )

            provider.state.value = membership()
            db.tripDao().upsert(
                db.tripDao().getById("trip-1")!!.copy(
                    status = TripStatus.ACTIVE,
                    submittedAt = null,
                ),
            )
            val validation = repo.addCatch(
                "trip-1",
                CatchInput("  ", 0L, null, null),
            ) as AppResult.Failure
            assertEquals(
                AppError.Validation(
                    listOf(
                        FieldError("species", ValidationCode.REQUIRED),
                        FieldError("weightGrams", ValidationCode.OUT_OF_RANGE),
                    ),
                ),
                validation.error,
            )
            assertTrue(repo.addCatch("trip-1", CatchInput("Tuna", 2_000L, null, null)) is AppResult.Success)
        } finally {
            db.close()
        }
    }

    @Test
    fun missingTombstonedParentsAndCorruptEntriesReturnNotFound() = runBlocking {
        val db = openMemoryDatabase()
        try {
            seedTrip(db)
            val provider = TestMembershipProvider(membership())
            var now = 1_000L
            var nextId = 0
            val repo = repository(db, provider, clock = { now }, ids = { "entry-${++nextId}" })

            val validCatch = CatchInput("Sardine", 1_000L, null, null)
            val validExpense = ExpenseInput(ExpenseCategory.FUEL, 1_000L, null, 1_000L)
            val validSale = SaleInput("Sardine", 1_000L, null, 2_000L, 1_000L)
            assertEquals(AppError.NotFound, (repo.addCatch("missing-trip", validCatch) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.addExpense("missing-trip", validExpense) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.addSale("missing-trip", validSale) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.updateCatch("missing-entry", validCatch) as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.deleteExpense("missing-entry") as AppResult.Failure).error)
            assertEquals(AppError.NotFound, (repo.updateSale("missing-entry", validSale) as AppResult.Failure).error)

            seedTrip(db, tripEntity(id = "trip-2", deletedAt = 50L))
            db.catchEntryDao().upsert(catchEntity(id = "catch-trip-2", tripId = "trip-2"))
            assertEquals(
                AppError.NotFound,
                (repo.addCatch("trip-2", validCatch) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.NotFound,
                (repo.updateCatch("catch-trip-2", validCatch) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.NotFound,
                (repo.deleteCatch("catch-trip-2") as AppResult.Failure).error,
            )
            assertNull(db.catchEntryDao().getById("catch-trip-2")?.deletedAt)

            // Entry row claiming another business is treated as missing/corrupt, never writable.
            db.catchEntryDao().upsert(catchEntity(id = "catch-cross", businessId = "business-2"))
            assertEquals(
                AppError.NotFound,
                (repo.updateCatch("catch-cross", validCatch) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.NotFound,
                (repo.deleteCatch("catch-cross") as AppResult.Failure).error,
            )
            assertEquals("Sardine", db.catchEntryDao().getById("catch-cross")?.species)
            assertNull(db.catchEntryDao().getById("catch-cross")?.deletedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun validationAndUnexpectedFailuresLeavePersistedEntriesUnchanged() = runBlocking {
        val db = openMemoryDatabase()
        try {
            seedTrip(db)
            val provider = TestMembershipProvider(membership())
            var now = 1_000L
            var nextId = 0
            val repo = repository(db, provider, clock = { now }, ids = { "entry-${++nextId}" })

            val catchInvalid = repo.addCatch(
                "trip-1",
                CatchInput("", 0L, "g".repeat(33), "n".repeat(501)),
            ) as AppResult.Failure
            assertEquals(
                AppError.Validation(
                    listOf(
                        FieldError("species", ValidationCode.REQUIRED),
                        FieldError("weightGrams", ValidationCode.OUT_OF_RANGE),
                        FieldError("qualityGrade", ValidationCode.TOO_LONG),
                        FieldError("notes", ValidationCode.TOO_LONG),
                    ),
                ),
                catchInvalid.error,
            )
            val expenseInvalid = repo.addExpense(
                "trip-1",
                ExpenseInput(ExpenseCategory.OTHER, 0L, "n".repeat(301), 0L),
            ) as AppResult.Failure
            assertEquals(
                AppError.Validation(
                    listOf(
                        FieldError("amountMinor", ValidationCode.OUT_OF_RANGE),
                        FieldError("note", ValidationCode.TOO_LONG),
                        FieldError("incurredAt", ValidationCode.OUT_OF_RANGE),
                    ),
                ),
                expenseInvalid.error,
            )
            val saleInvalid = repo.addSale(
                "trip-1",
                SaleInput("s".repeat(81), 0L, "b".repeat(81), 0L, 0L),
            ) as AppResult.Failure
            assertEquals(
                AppError.Validation(
                    listOf(
                        FieldError("species", ValidationCode.TOO_LONG),
                        FieldError("weightGrams", ValidationCode.OUT_OF_RANGE),
                        FieldError("buyerName", ValidationCode.TOO_LONG),
                        FieldError("totalAmountMinor", ValidationCode.OUT_OF_RANGE),
                        FieldError("soldAt", ValidationCode.OUT_OF_RANGE),
                    ),
                ),
                saleInvalid.error,
            )
            assertEquals(TripEntries(), repo.observeEntries("trip-1").first())

            val catch = (repo.addCatch("trip-1", CatchInput("Sardine", 1_000L, null, null)) as AppResult.Success).value
            now = 2_000L
            val expense = (repo.addExpense("trip-1", ExpenseInput(ExpenseCategory.ICE, 500L, null, 1_500L)) as AppResult.Success).value
            now = 3_000L
            val sale = (repo.addSale("trip-1", SaleInput("Sardine", 1_000L, null, 2_000L, 2_500L)) as AppResult.Success).value

            val failingRepo = repository(
                db = db,
                provider = provider,
                clock = { error("forced failure") },
                ids = { "new-entry" },
            )
            val rawCatchBefore = db.catchEntryDao().getById(catch.id)
            val rawExpenseBefore = db.expenseDao().getById(expense.id)
            val rawSaleBefore = db.saleDao().getById(sale.id)

            assertEquals(
                AppError.Unexpected,
                (failingRepo.updateCatch(catch.id, CatchInput("Tuna", 2_000L, null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Unexpected,
                (failingRepo.addExpense("trip-1", ExpenseInput(ExpenseCategory.FUEL, 1L, null, 1L)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Unexpected,
                (failingRepo.deleteSale(sale.id) as AppResult.Failure).error,
            )

            assertEquals(rawCatchBefore, db.catchEntryDao().getById(catch.id))
            assertEquals(rawExpenseBefore, db.expenseDao().getById(expense.id))
            assertEquals(rawSaleBefore, db.saleDao().getById(sale.id))
            assertEquals(1, db.expenseDao().getActiveByTrip("trip-1").size)
            assertEquals(1, db.saleDao().getActiveByTrip("trip-1").size)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-entry-test-"
    }
}
