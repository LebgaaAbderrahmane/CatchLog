package com.lebgaa.catchlog.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class RoomVesselRepositoryTest {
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
        businessId: String = "business-1",
        role: UserRole = UserRole.OWNER,
        userId: String = "user-1",
    ) = ActiveMembership(userId, businessId, role)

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
        ids: () -> String,
    ) = RoomVesselRepository(
        database = db,
        membershipProvider = provider,
        transactionRunner = RoomTransactionRunner(db),
        clock = clock,
        idGenerator = ids,
    )

    @Test
    fun ownerCrudSurvivesReopenAndTombstoneIsExcluded() = runBlocking {
        val name = "$TEST_DB_PREFIX-${UUID.randomUUID()}"
        val provider = TestMembershipProvider(membership())
        val ids = AtomicInteger(0)
        var now = 1_000L
        var db = openFileDatabase(name)
        try {
            var repo = repository(db, provider, clock = { now }, ids = { "vessel-${ids.incrementAndGet()}" })

            val created = (repo.createVessel(VesselInput("  Boat One ", " REG-1 ", "   ")) as AppResult.Success).value
            assertEquals("Boat One", created.name)
            assertEquals("REG-1", created.registrationNumber)
            assertNull(created.notes)
            assertEquals("business-1", created.businessId)
            assertEquals(SyncState.PENDING, created.syncState)
            assertEquals(1_000L, created.createdAt)
            assertNull(created.deletedAt)

            db.close()
            db = openFileDatabase(name)
            now = 2_000L
            repo = repository(db, provider, clock = { now }, ids = { "vessel-${ids.incrementAndGet()}" })

            val afterReopen = repo.observeVessels().first()
            assertEquals(listOf(created.id), afterReopen.map { it.id })
            assertNotNull(repo.observeVessel(created.id).first())

            val updated = (repo.updateVessel(
                created.id,
                VesselInput("Boat Alpha", "  ", "Main vessel"),
            ) as AppResult.Success).value
            assertEquals("Boat Alpha", updated.name)
            assertNull(updated.registrationNumber)
            assertEquals("Main vessel", updated.notes)
            assertEquals(SyncState.PENDING, updated.syncState)
            assertEquals(1_000L, updated.createdAt)
            assertEquals(2_000L, updated.localUpdatedAt)

            assertTrue(repo.deleteVessel(created.id) is AppResult.Success)
            assertTrue(repo.observeVessels().first().isEmpty())
            assertNull(repo.observeVessel(created.id).first())

            val tombstoned = db.vesselDao().getById(created.id)
            assertNotNull(tombstoned)
            assertEquals(2_000L, tombstoned?.deletedAt)
            assertEquals(2_000L, tombstoned?.localUpdatedAt)
            assertEquals(SyncState.PENDING, tombstoned?.syncState)
        } finally {
            if (db.isOpen) db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun captainCanReadActiveVesselsButEveryWriteIsDenied() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            val repo = repository(db, provider, ids = { "vessel-1" })
            val created = (repo.createVessel(VesselInput("Boat One", null, null)) as AppResult.Success).value

            provider.state.value = membership(role = UserRole.CAPTAIN, userId = "captain-1")
            assertEquals(listOf("vessel-1"), repo.observeVessels().first().map { it.id })
            assertEquals("Boat One", repo.observeVessel(created.id).first()?.name)

            assertEquals(
                AppError.PermissionDenied,
                (repo.createVessel(VesselInput("Boat Two", null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.PermissionDenied,
                (repo.updateVessel(created.id, VesselInput("Changed", null, null)) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.PermissionDenied,
                (repo.deleteVessel(created.id) as AppResult.Failure).error,
            )

            val unchanged = db.vesselDao().getById(created.id)
            assertEquals("Boat One", unchanged?.name)
            assertNull(unchanged?.deletedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun duplicateNamesAreCaseInsensitiveOnlyWithinTheSameBusiness() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            val ids = AtomicInteger(0)
            val repo = repository(db, provider, ids = { "vessel-${ids.incrementAndGet()}" })

            assertTrue(repo.createVessel(VesselInput("Boat One", null, null)) is AppResult.Success)
            val duplicate = repo.createVessel(VesselInput("  bOaT oNe ", null, null))
            assertEquals(
                AppError.Validation(listOf(FieldError("name", ValidationCode.DUPLICATE_NAME))),
                (duplicate as AppResult.Failure).error,
            )

            provider.state.value = membership(businessId = "business-2", userId = "user-2")
            val otherBusinessVessel = repo.createVessel(VesselInput("Boat One", null, null))
            assertTrue(otherBusinessVessel is AppResult.Success)
            assertEquals(listOf("business-2"), repo.observeVessels().first().map { it.businessId })

            provider.state.value = membership()
            assertEquals(listOf("business-1"), repo.observeVessels().first().map { it.businessId })
            assertEquals(1, repo.observeVessels().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun referencedVesselDeleteIsBlockedWithoutChangingVesselOrTrip() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            val repo = repository(db, provider, ids = { "vessel-1" })
            val vessel = (repo.createVessel(VesselInput("Boat One", null, null)) as AppResult.Success).value
            db.tripDao().upsert(
                TripEntity(
                    id = "trip-1",
                    businessId = "business-1",
                    tripReference = "TR-19700101-TRIP01",
                    vesselId = vessel.id,
                    captainId = "captain-1",
                    captainNameSnapshot = "Captain One",
                    status = TripStatus.DRAFT,
                    departureAt = 5_000L,
                    createdAt = 1_000L,
                    localUpdatedAt = 1_000L,
                ),
            )

            assertEquals(
                AppError.VesselInUse,
                (repo.deleteVessel(vessel.id) as AppResult.Failure).error,
            )
            val unchanged = db.vesselDao().getById(vessel.id)
            assertEquals("Boat One", unchanged?.name)
            assertNull(unchanged?.deletedAt)
            assertNotNull(db.tripDao().getById("trip-1"))
            assertEquals(1, repo.observeVessels().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun validationAndUnexpectedTransactionFailuresAreSafeAndLeaveNoPartialUpdate() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val provider = TestMembershipProvider(membership())
            val repo = repository(db, provider, ids = { "vessel-1" })

            val invalid = repo.createVessel(VesselInput("   ", "x".repeat(41), "y".repeat(501)))
            assertEquals(
                AppError.Validation(
                    listOf(
                        FieldError("name", ValidationCode.REQUIRED),
                        FieldError("registrationNumber", ValidationCode.TOO_LONG),
                        FieldError("notes", ValidationCode.TOO_LONG),
                    ),
                ),
                (invalid as AppResult.Failure).error,
            )
            assertTrue(repo.observeVessels().first().isEmpty())

            val vessel = (repo.createVessel(VesselInput("Boat One", null, null)) as AppResult.Success).value
            val failingRepo = repository(
                db = db,
                provider = provider,
                clock = { error("forced transaction failure") },
                ids = { "unused" },
            )

            val failed = failingRepo.updateVessel(vessel.id, VesselInput("Changed Name", null, null))
            assertEquals(AppError.Unexpected, (failed as AppResult.Failure).error)

            val unchanged = db.vesselDao().getById(vessel.id)
            assertEquals("Boat One", unchanged?.name)
            assertFalse(unchanged?.deletedAt != null)
            assertEquals(SyncState.PENDING, unchanged?.syncState)
            assertEquals(1_000L, unchanged?.localUpdatedAt)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-vessel-test-"
    }
}
