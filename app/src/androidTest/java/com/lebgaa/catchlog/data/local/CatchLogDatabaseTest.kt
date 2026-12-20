package com.lebgaa.catchlog.data.local

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CatchLogDatabaseTest {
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

    private fun openFileDatabase(name: String): CatchLogDatabase =
        Room.databaseBuilder(context, CatchLogDatabase::class.java, name)
            .allowMainThreadQueries()
            .build()

    private fun openMemoryDatabase(): CatchLogDatabase =
        Room.inMemoryDatabaseBuilder(context, CatchLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun business() = BusinessEntity(
        id = "business-1",
        ownerId = "owner-1",
        name = "Demo",
        currencyCode = "DZD",
        createdAt = 1L,
        localUpdatedAt = 1L,
    )

    private fun profile() = ProfileEntity(
        id = "owner-1",
        fullName = "Owner One",
        businessId = "business-1",
        role = UserRole.OWNER,
        createdAt = 1L,
        localUpdatedAt = 1L,
    )

    private fun vessel(id: String = "vessel-1", deletedAt: Long? = null) = VesselEntity(
        id = id,
        businessId = "business-1",
        name = "Boat $id",
        createdAt = 1L,
        localUpdatedAt = 1L,
        deletedAt = deletedAt,
    )

    private fun trip(
        id: String = "trip-1",
        vesselId: String = "vessel-1",
        deletedAt: Long? = null,
    ) = TripEntity(
        id = id,
        businessId = "business-1",
        tripReference = "TR-19700101-${id.takeLast(6).uppercase()}",
        vesselId = vesselId,
        captainId = "captain-1",
        captainNameSnapshot = "Captain One",
        status = TripStatus.DRAFT,
        departureAt = 10_000L,
        createdAt = 1L,
        localUpdatedAt = 1L,
        deletedAt = deletedAt,
    )

    @Test
    fun requiredTablesAndInitialDaoDataSurviveDatabaseReopen() = runBlocking {
        val name = "$TEST_DB_PREFIX-${UUID.randomUUID()}"
        var db = openFileDatabase(name)
        try {
            db.profileDao().upsert(profile())
            db.businessDao().upsert(business())
            db.vesselDao().upsert(vessel())
            db.tripDao().upsert(trip())
            db.catchEntryDao().upsert(
                CatchEntryEntity(
                    id = "catch-1",
                    businessId = "business-1",
                    tripId = "trip-1",
                    species = "Sardine",
                    weightGrams = 5_000L,
                    createdAt = 1L,
                    localUpdatedAt = 1L,
                ),
            )
            db.expenseDao().upsert(
                ExpenseEntity(
                    id = "expense-1",
                    businessId = "business-1",
                    tripId = "trip-1",
                    category = ExpenseCategory.FUEL,
                    amountMinor = 1_000L,
                    incurredAt = 2L,
                    createdAt = 1L,
                    localUpdatedAt = 1L,
                ),
            )
            db.saleDao().upsert(
                SaleEntity(
                    id = "sale-1",
                    businessId = "business-1",
                    tripId = "trip-1",
                    species = "Sardine",
                    weightGrams = 4_000L,
                    totalAmountMinor = 5_000L,
                    soldAt = 3L,
                    createdAt = 1L,
                    localUpdatedAt = 1L,
                ),
            )
            db.close()

            db = openFileDatabase(name)
            assertEquals("Owner One", db.profileDao().getById("owner-1")?.fullName)
            assertEquals("DZD", db.businessDao().getById("business-1")?.currencyCode)
            assertNotNull(db.vesselDao().getById("vessel-1"))
            assertNotNull(db.tripDao().getById("trip-1"))
            assertEquals(1, db.catchEntryDao().observeActiveByTrip("trip-1").first().size)
            assertEquals(1, db.expenseDao().observeActiveByTrip("trip-1").first().size)
            assertEquals(1, db.saleDao().observeActiveByTrip("trip-1").first().size)

            val tables = mutableSetOf<String>()
            db.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
            ).use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            assertTrue(tables.containsAll(EXPECTED_TABLES))
        } finally {
            if (db.isOpen) db.close()
        }
    }

    @Test
    fun foreignKeysRejectOrphansAndTombstonesAreExcluded() = runBlocking {
        val db = openMemoryDatabase()
        try {
            try {
                db.tripDao().upsert(trip(vesselId = "missing-vessel"))
                fail("Trip with missing vessel must violate foreign key")
            } catch (_: SQLiteConstraintException) {
                // Expected.
            }

            db.vesselDao().upsert(vessel())
            db.tripDao().upsert(trip())
            try {
                db.catchEntryDao().upsert(
                    CatchEntryEntity(
                        id = "orphan-catch",
                        businessId = "business-1",
                        tripId = "missing-trip",
                        species = "Sardine",
                        weightGrams = 1_000L,
                        createdAt = 1L,
                        localUpdatedAt = 1L,
                    ),
                )
                fail("Catch with missing parent trip must violate foreign key")
            } catch (_: SQLiteConstraintException) {
                // Expected.
            }

            db.vesselDao().upsert(vessel(id = "vessel-deleted", deletedAt = 50L))
            db.tripDao().upsert(trip(id = "trip-deleted", deletedAt = 50L))
            db.catchEntryDao().upsert(
                CatchEntryEntity(
                    id = "catch-deleted",
                    businessId = "business-1",
                    tripId = "trip-1",
                    species = "Tuna",
                    weightGrams = 1_000L,
                    createdAt = 1L,
                    localUpdatedAt = 1L,
                    deletedAt = 50L,
                ),
            )

            assertEquals(listOf("vessel-1"), db.vesselDao().observeActive("business-1").first().map { it.id })
            assertNull(db.vesselDao().observeActiveById("business-1", "vessel-deleted").first())
            assertEquals(listOf("trip-1"), db.tripDao().observeForOwner("business-1").first().map { it.id })
            assertEquals(listOf("trip-1"), db.tripDao().observeForCaptain("business-1", "captain-1").first().map { it.id })
            assertEquals(1, db.tripDao().countActiveByVessel("vessel-1"))
            assertEquals(0, db.tripDao().countActiveByVessel("vessel-deleted"))
            assertEquals(emptyList<String>(), db.catchEntryDao().observeActiveByTrip("trip-1").first().map { it.id })
        } finally {
            db.close()
        }
    }

    @Test
    fun transactionRunnerCommitsTogetherAndRollsBackOnFailure() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.vesselDao().upsert(vessel())
            val runner = RoomTransactionRunner(db)

            runner.runInTransaction {
                val current = db.vesselDao().getById("vessel-1")!!
                db.vesselDao().upsert(
                    current.copy(
                        name = "Renamed",
                        localUpdatedAt = 2L,
                        syncState = SyncState.PENDING,
                    ),
                )
            }
            val committed = db.vesselDao().getById("vessel-1")!!
            assertEquals("Renamed", committed.name)
            assertEquals(SyncState.PENDING, committed.syncState)

            try {
                runner.runInTransaction {
                    val current = db.vesselDao().getById("vessel-1")!!
                    db.vesselDao().upsert(
                        current.copy(
                            name = "Should Roll Back",
                            localUpdatedAt = 3L,
                            syncState = SyncState.ERROR,
                        ),
                    )
                    throw IllegalStateException("forced failure")
                }
                fail("Forced transaction failure must propagate")
            } catch (_: IllegalStateException) {
                // Expected.
            }

            val afterFailure = db.vesselDao().getById("vessel-1")!!
            assertEquals("Renamed", afterFailure.name)
            assertEquals(SyncState.PENDING, afterFailure.syncState)
            assertEquals(2L, afterFailure.localUpdatedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun forcedFailureRollsBackParentTripChildAndDirtyMetadata() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.vesselDao().upsert(vessel())
            val runner = RoomTransactionRunner(db)

            try {
                runner.runInTransaction {
                    db.tripDao().upsert(
                        trip().copy(
                            localUpdatedAt = 10L,
                            syncState = SyncState.PENDING,
                        ),
                    )
                    db.catchEntryDao().upsert(
                        CatchEntryEntity(
                            id = "catch-pending",
                            businessId = "business-1",
                            tripId = "trip-1",
                            species = "Sardine",
                            weightGrams = 1_000L,
                            createdAt = 10L,
                            localUpdatedAt = 10L,
                            syncState = SyncState.PENDING,
                        ),
                    )
                    throw IllegalStateException("forced parent-child failure")
                }
                fail("Forced transaction failure must propagate")
            } catch (_: IllegalStateException) {
                // Expected.
            }

            assertNull(db.tripDao().getById("trip-1"))
            assertTrue(db.catchEntryDao().observeActiveByTrip("trip-1").first().isEmpty())
            val untouchedVessel = db.vesselDao().getById("vessel-1")!!
            assertEquals(SyncState.CLEAN, untouchedVessel.syncState)
            assertEquals(1L, untouchedVessel.localUpdatedAt)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-test-"
        val EXPECTED_TABLES = setOf(
            "profiles",
            "businesses",
            "vessels",
            "trips",
            "catch_entries",
            "expenses",
            "sales",
        )
    }
}
