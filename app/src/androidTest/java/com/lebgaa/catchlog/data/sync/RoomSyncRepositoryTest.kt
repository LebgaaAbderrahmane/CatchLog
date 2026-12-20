package com.lebgaa.catchlog.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.FakeSyncRemote
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.data.local.toEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomSyncRepositoryTest {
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

    private fun authFor(userId: String): FakeAuthRepository =
        FakeAuthRepository(
            FakeCatchLogStore(
                initialSession = SessionState.Authenticated(userId, "$userId@example.test"),
            ),
        )

    private fun repository(
        db: CatchLogDatabase,
        membership: ActiveMembership?,
        remote: FakeSyncRemote,
        store: SyncStatusStore = InMemorySyncStatusStore(),
        clock: () -> Long = { 50_000L },
        userId: String = membership?.userId ?: "captain-1",
    ) = RoomSyncRepository(
        database = db,
        authRepository = authFor(userId),
        membershipProvider = TestMembershipProvider(membership),
        remote = remote,
        transactionRunner = RoomTransactionRunner(db),
        statusStore = store,
        clock = clock,
    )

    private fun profile(
        id: String = "captain-1",
        businessId: String? = "business-1",
        role: UserRole? = UserRole.CAPTAIN,
        fullName: String = "Captain One",
        syncState: SyncState = SyncState.CLEAN,
        remoteUpdatedAt: Long? = 1_000L,
    ) = UserProfile(
        id = id,
        fullName = fullName,
        phone = null,
        businessId = businessId,
        role = role,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = null,
    )

    private fun business(
        id: String = "business-1",
        ownerId: String = "owner-1",
    ) = Business(
        id = id,
        ownerId = ownerId,
        name = "Business One",
        currencyCode = "DZD",
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = 1_000L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )

    private fun vessel(
        id: String,
        businessId: String = "business-1",
        name: String = "Boat $id",
        deletedAt: Long? = null,
        syncState: SyncState = SyncState.PENDING,
        remoteUpdatedAt: Long? = 1_000L,
        localUpdatedAt: Long = 1_000L,
    ) = Vessel(
        id = id,
        businessId = businessId,
        name = name,
        registrationNumber = null,
        notes = null,
        createdAt = 1_000L,
        localUpdatedAt = localUpdatedAt,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun trip(
        id: String,
        businessId: String = "business-1",
        vesselId: String = "vessel-1",
        captainId: String = "captain-1",
        status: TripStatus = TripStatus.DRAFT,
        notes: String? = null,
        deletedAt: Long? = null,
        submittedAt: Long? = null,
        syncState: SyncState = SyncState.PENDING,
        remoteUpdatedAt: Long? = 1_000L,
        localUpdatedAt: Long = 1_000L,
    ) = Trip(
        id = id,
        businessId = businessId,
        tripReference = "TR-20261220-000001",
        vesselId = vesselId,
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = status,
        departureAt = 10_000L,
        returnAt = null,
        generalArea = null,
        notes = notes,
        submittedAt = submittedAt,
        createdAt = 1_000L,
        localUpdatedAt = localUpdatedAt,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun catchEntry(
        id: String,
        tripId: String,
        businessId: String = "business-1",
        notes: String? = null,
        deletedAt: Long? = null,
        syncState: SyncState = SyncState.PENDING,
        remoteUpdatedAt: Long? = 1_000L,
    ) = CatchEntry(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = "Sardine",
        weightGrams = 1_000L,
        qualityGrade = null,
        notes = notes,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun expense(
        id: String,
        tripId: String,
        businessId: String = "business-1",
        deletedAt: Long? = null,
        syncState: SyncState = SyncState.PENDING,
        remoteUpdatedAt: Long? = 1_000L,
    ) = Expense(
        id = id,
        businessId = businessId,
        tripId = tripId,
        category = ExpenseCategory.FUEL,
        amountMinor = 2_000L,
        note = null,
        incurredAt = 1_000L,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun sale(
        id: String,
        tripId: String,
        businessId: String = "business-1",
        deletedAt: Long? = null,
        syncState: SyncState = SyncState.PENDING,
        remoteUpdatedAt: Long? = 1_000L,
    ) = Sale(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = "Sardine",
        weightGrams = 1_000L,
        buyerName = null,
        totalAmountMinor = 3_000L,
        soldAt = 1_000L,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = remoteUpdatedAt,
        syncState = syncState,
        lastSyncError = null,
        deletedAt = deletedAt,
    )

    private fun <T> remoteCopy(
        record: T,
        remoteUpdatedAt: Long,
    ): T {
        @Suppress("UNCHECKED_CAST")
        return when (record) {
            is UserProfile -> record.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = remoteUpdatedAt,
            )

            is Vessel -> record.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = remoteUpdatedAt,
            )

            is Trip -> record.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = remoteUpdatedAt,
            )

            is CatchEntry -> record.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = remoteUpdatedAt,
            )

            is Expense -> record.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = remoteUpdatedAt,
            )

            is Sale -> record.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = remoteUpdatedAt,
            )

            else -> record
        } as T
    }

    private suspend fun seedCommon(db: CatchLogDatabase, remote: FakeSyncRemote) {
        val owner = profile(
            id = "owner-1",
            role = UserRole.OWNER,
            fullName = "Owner One",
        )
        val biz = business()
        db.profileDao().upsert(owner.toEntity())
        db.businessDao().upsert(biz.toEntity())
        db.vesselDao().upsert(
            vessel(
                id = "vessel-1",
                name = "Seed Boat",
                syncState = SyncState.CLEAN,
                remoteUpdatedAt = 1_000L,
            ).toEntity(),
        )
        remote.profiles[owner.id] = owner
        remote.business = biz
    }

    @Test
    fun offlineWorkflowPushesInDependencyOrderSyncsStagedSubmissionAndIsIdempotentOnRepeat() =
        runBlocking {
            val db = openMemoryDatabase()
            try {
                val remote = FakeSyncRemote()
                val provider = TestMembershipProvider(membership())
                seedCommon(db, remote)
                // Local dirty profile edit with matching expected remote timestamp.
                val localProfile = profile(
                    fullName = "Captain Edited",
                    syncState = SyncState.PENDING,
                    remoteUpdatedAt = 1_000L,
                )
                db.profileDao().upsert(localProfile.toEntity())
                remote.profiles[localProfile.id] = remoteCopy(
                    profile(fullName = "Captain One"),
                    remoteUpdatedAt = 1_000L,
                )
                val staleVessel = vessel(
                    id = "vessel-0",
                    name = "Stale Syncing Boat",
                    syncState = SyncState.SYNCING,
                    remoteUpdatedAt = null,
                )
                val newVessel = vessel(
                    id = "vessel-1",
                    name = "New Boat",
                    remoteUpdatedAt = null,
                )
                val oldRemoteVessel = vessel(id = "vessel-2", name = "Old Boat")
                val updatedVessel = oldRemoteVessel.copy(
                    name = "Updated Boat",
                    syncState = SyncState.PENDING,
                    remoteUpdatedAt = 1_000L,
                )
                db.vesselDao().upsert(staleVessel.toEntity())
                db.vesselDao().upsert(newVessel.toEntity())
                db.vesselDao().upsert(updatedVessel.toEntity())
                remote.vessels[oldRemoteVessel.id] = remoteCopy(oldRemoteVessel, 1_000L)

                val localTrip = trip(
                    id = "trip-1",
                    vesselId = "vessel-1",
                    status = TripStatus.SUBMITTED,
                    submittedAt = 5_000L,
                    remoteUpdatedAt = null,
                )
                val localCatch = catchEntry(
                    id = "catch-1",
                    tripId = "trip-1",
                    remoteUpdatedAt = null,
                )
                val localExpense = expense(
                    id = "expense-1",
                    tripId = "trip-1",
                    remoteUpdatedAt = null,
                )
                val localSale = sale(
                    id = "sale-1",
                    tripId = "trip-1",
                    remoteUpdatedAt = null,
                )
                db.tripDao().upsert(localTrip.toEntity())
                db.catchEntryDao().upsert(localCatch.toEntity())
                db.expenseDao().upsert(localExpense.toEntity())
                db.saleDao().upsert(localSale.toEntity())

                val statusStore = InMemorySyncStatusStore(initial = 123L)
                var now = 50_000L
                val repo = repository(
                    db = db,
                    membership = membership(),
                    remote = remote,
                    store = statusStore,
                    clock = { now },
                )
                val before = repo.observeSyncStatus().first()
                assertEquals(8, before.pendingCount)
                assertFalse(before.isRunning)
                assertEquals(123L, before.lastSuccessfulSyncAt)

                val first = repo.syncNow() as AppResult.Success
                val summary = first.value
                assertEquals(
                    listOf(
                        "profile:captain-1",
                        "vessel:vessel-0",
                        "vessel:vessel-1",
                        "vessel:vessel-2",
                        "trip-base:trip-1",
                        "catch:catch-1",
                        "expense:expense-1",
                        "sale:sale-1",
                        "trip-status:trip-1:ACTIVE",
                        "trip-status:trip-1:SUBMITTED",
                    ),
                    remote.pushLog,
                )
                assertEquals(8, summary.pushedCount)
                assertEquals(1, remote.pullCount)
                // profile + business + 3 vessels + trip + 3 entries
                assertEquals(9, summary.pulledCount)
                assertEquals(0, summary.pendingCount)
                assertTrue(summary.conflictTripIds.isEmpty())
                assertEquals(now, summary.completedAt)
                assertEquals(now, statusStore.lastSuccessfulSyncAt.first())

                assertEquals(TripStatus.SUBMITTED, remote.trips["trip-1"]?.status)
                assertNotNull(remote.trips["trip-1"]?.submittedAt)
                assertEquals("Updated Boat", remote.vessels["vessel-2"]?.name)
                assertEquals("Captain Edited", remote.profiles["captain-1"]?.fullName)

                val syncedTrip = db.tripDao().getById("trip-1")!!.toDomain()
                assertEquals(SyncState.CLEAN, syncedTrip.syncState)
                assertEquals(TripStatus.SUBMITTED, syncedTrip.status)
                assertEquals(remote.trips["trip-1"]?.submittedAt, syncedTrip.submittedAt)
                assertEquals(remote.trips["trip-1"]?.remoteUpdatedAt, syncedTrip.remoteUpdatedAt)
                assertEquals(
                    SyncState.CLEAN,
                    db.catchEntryDao().getById("catch-1")!!.toDomain().syncState,
                )
                assertEquals(
                    SyncState.CLEAN,
                    db.profileDao().getById("captain-1")!!.toDomain().syncState,
                )

                val afterFirst = repo.observeSyncStatus().first()
                assertEquals(0, afterFirst.pendingCount)
                assertEquals(now, afterFirst.lastSuccessfulSyncAt)
                assertNull(afterFirst.lastError)
                assertTrue(afterFirst.conflictTripIds.isEmpty())

                val localUpdatedBefore = db.tripDao().getById("trip-1")!!.localUpdatedAt
                val pushLogSize = remote.pushLog.size
                now = 60_000L
                val second = repo.syncNow() as AppResult.Success
                assertEquals(pushLogSize, remote.pushLog.size)
                assertEquals(0, second.value.pushedCount)
                assertEquals(2, remote.pullCount)
                assertEquals(9, second.value.pulledCount)
                assertEquals(0, second.value.pendingCount)
                assertEquals(now, second.value.completedAt)
                assertEquals(localUpdatedBefore, db.tripDao().getById("trip-1")?.localUpdatedAt)
                assertEquals(1, remote.trips.size)
                assertEquals(1, remote.catches.size)
            } finally {
                db.close()
            }
        }

    @Test
    fun existingRecordsPushUpdatesAndTombstonesChildrenBeforeParentTripAndVessel() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)

            val oldVessel = vessel(id = "vessel-old", name = "Old Vessel", syncState = SyncState.CLEAN)
            remote.vessels[oldVessel.id] = oldVessel
            val tombstonedVessel = oldVessel.copy(
                deletedAt = 4_000L,
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            db.vesselDao().upsert(tombstonedVessel.toEntity())

            val deletedTripRemote = trip(
                id = "trip-old",
                vesselId = "vessel-old",
                status = TripStatus.DRAFT,
                syncState = SyncState.CLEAN,
            )
            remote.trips[deletedTripRemote.id] = deletedTripRemote
            val deletedTripLocal = deletedTripRemote.copy(
                deletedAt = 4_000L,
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            db.tripDao().upsert(deletedTripLocal.toEntity())

            val oldCatch = catchEntry(id = "catch-old", tripId = "trip-old", syncState = SyncState.CLEAN)
            remote.catches[oldCatch.id] = oldCatch
            val deletedCatch = oldCatch.copy(
                deletedAt = 4_000L,
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            db.catchEntryDao().upsert(deletedCatch.toEntity())

            val activeTrip = trip(
                id = "trip-active",
                vesselId = "vessel-old",
                status = TripStatus.ACTIVE,
                syncState = SyncState.CLEAN,
            )
            remote.trips[activeTrip.id] = activeTrip
            db.tripDao().upsert(activeTrip.toEntity())

            val editedRemoteCatch = catchEntry(
                id = "catch-edit",
                tripId = "trip-active",
                notes = "old",
                syncState = SyncState.CLEAN,
            )
            remote.catches[editedRemoteCatch.id] = editedRemoteCatch
            db.catchEntryDao().upsert(
                editedRemoteCatch.copy(
                    notes = "new",
                    syncState = SyncState.PENDING,
                    remoteUpdatedAt = 1_000L,
                ).toEntity(),
            )

            val newExpense = expense(
                id = "expense-new",
                tripId = "trip-active",
                remoteUpdatedAt = null,
            )
            db.expenseDao().upsert(newExpense.toEntity())

            val deletedSaleRemote = sale(
                id = "sale-del",
                tripId = "trip-active",
                syncState = SyncState.CLEAN,
            )
            remote.sales[deletedSaleRemote.id] = deletedSaleRemote
            db.saleDao().upsert(
                deletedSaleRemote.copy(
                    deletedAt = 5_000L,
                    syncState = SyncState.PENDING,
                    remoteUpdatedAt = 1_000L,
                ).toEntity(),
            )

            val repo = repository(
                db = db,
                membership = membership(),
                remote = remote,
                clock = { 70_000L },
            )
            val summary = (repo.syncNow() as AppResult.Success).value
            assertEquals(
                listOf(
                    "catch:catch-edit",
                    "expense:expense-new",
                    "catch:catch-old",
                    "sale:sale-del",
                    "trip-tombstone:trip-old",
                    "vessel-tombstone:vessel-old",
                ),
                remote.pushLog,
            )
            assertEquals(6, summary.pushedCount)
            assertEquals(0, summary.pendingCount)
            assertEquals("new", remote.catches["catch-edit"]?.notes)
            assertEquals(5_000L, remote.sales["sale-del"]?.deletedAt)
            assertEquals(4_000L, remote.catches["catch-old"]?.deletedAt)
            assertEquals(4_000L, remote.trips["trip-old"]?.deletedAt)
            assertEquals(4_000L, remote.vessels["vessel-old"]?.deletedAt)
            assertNotNull(remote.expenses["expense-new"])
            assertEquals(SyncState.CLEAN, db.tripDao().getById("trip-old")!!.toDomain().syncState)
            assertEquals(SyncState.CLEAN, db.vesselDao().getById("vessel-old")!!.toDomain().syncState)
        } finally {
            db.close()
        }
    }

    @Test
    fun neverSyncedTombstonedTripIsInsertedAloneAndDirtyChildrenBecomeClean() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            val trip = trip(
                id = "trip-new-deleted",
                deletedAt = 3_000L,
                remoteUpdatedAt = null,
            )
            db.tripDao().upsert(trip.toEntity())
            db.catchEntryDao().upsert(
                catchEntry(
                    id = "catch-new-deleted",
                    tripId = trip.id,
                    deletedAt = 3_000L,
                    remoteUpdatedAt = null,
                ).toEntity(),
            )
            db.expenseDao().upsert(
                expense(
                    id = "expense-new-deleted",
                    tripId = trip.id,
                    deletedAt = 3_000L,
                    remoteUpdatedAt = null,
                ).toEntity(),
            )
            db.saleDao().upsert(
                sale(
                    id = "sale-new-deleted",
                    tripId = trip.id,
                    deletedAt = 3_000L,
                    remoteUpdatedAt = null,
                ).toEntity(),
            )

            val repo = repository(db, membership(), remote, clock = { 80_000L })
            val summary = (repo.syncNow() as AppResult.Success).value
            assertEquals(listOf("trip-tombstone:trip-new-deleted"), remote.pushLog)
            assertEquals(1, summary.pushedCount)
            assertEquals(0, summary.pendingCount)
            assertEquals(3_000L, remote.trips[trip.id]?.deletedAt)
            assertEquals(TripStatus.DRAFT, remote.trips[trip.id]?.status)
            assertTrue(remote.catches.isEmpty())
            assertTrue(remote.expenses.isEmpty())
            assertTrue(remote.sales.isEmpty())
            assertEquals(SyncState.CLEAN, db.tripDao().getById(trip.id)!!.toDomain().syncState)
            assertEquals(
                SyncState.CLEAN,
                db.catchEntryDao().getById("catch-new-deleted")!!.toDomain().syncState,
            )
            assertEquals(
                SyncState.CLEAN,
                db.expenseDao().getById("expense-new-deleted")!!.toDomain().syncState,
            )
            assertEquals(
                SyncState.CLEAN,
                db.saleDao().getById("sale-new-deleted")!!.toDomain().syncState,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun remoteConflictPreservesLocalTripGroupAndExcludesItFromAutomaticPush() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            val provider = TestMembershipProvider(membership())
            seedCommon(db, remote)
            val localConflictTrip = trip(
                id = "trip-conflict",
                notes = "local edit",
                remoteUpdatedAt = 1_000L,
            )
            val localConflictCatch = catchEntry(
                id = "catch-conflict",
                tripId = "trip-conflict",
                notes = "local catch edit",
                remoteUpdatedAt = 1_000L,
            )
            db.tripDao().upsert(localConflictTrip.toEntity())
            db.catchEntryDao().upsert(localConflictCatch.toEntity())

            remote.trips["trip-conflict"] = remoteCopy(
                trip(
                    id = "trip-conflict",
                    notes = "remote newer",
                    syncState = SyncState.CLEAN,
                ),
                remoteUpdatedAt = 2_000L,
            )
            remote.catches["catch-conflict"] = remoteCopy(
                catchEntry(
                    id = "catch-conflict",
                    tripId = "trip-conflict",
                    notes = "remote catch edit",
                    syncState = SyncState.CLEAN,
                ),
                remoteUpdatedAt = 2_000L,
            )
            // Unrelated dirty vessel still synchronizes.
            val unrelated = vessel(
                id = "vessel-unrelated",
                name = "Unrelated",
                remoteUpdatedAt = null,
            )
            db.vesselDao().upsert(unrelated.toEntity())

            val repo = repository(db, membership(), remote, clock = { 90_000L })
            val first = repo.syncNow() as AppResult.Success
            assertEquals(1, first.value.pushedCount)
            assertEquals(0, first.value.pendingCount - 2)
            assertEquals(setOf("trip-conflict"), first.value.conflictTripIds)
            assertEquals(listOf("vessel:vessel-unrelated", "trip-base:trip-conflict"), remote.pushLog)

            assertEquals("local edit", db.tripDao().getById("trip-conflict")!!.notes)
            assertEquals(
                SyncState.CONFLICT,
                db.tripDao().getById("trip-conflict")!!.toDomain().syncState,
            )
            assertEquals(
                SyncErrorCode.CONFLICT,
                db.tripDao().getById("trip-conflict")!!.toDomain().lastSyncError,
            )
            assertEquals("local catch edit", db.catchEntryDao().getById("catch-conflict")!!.notes)
            assertEquals(
                SyncState.CONFLICT,
                db.catchEntryDao().getById("catch-conflict")!!.toDomain().syncState,
            )
            // Remote newer version was not overwritten by push.
            assertEquals("remote newer", remote.trips["trip-conflict"]?.notes)
            assertEquals("remote catch edit", remote.catches["catch-conflict"]?.notes)

            val status = repo.observeSyncStatus().first()
            assertEquals(setOf("trip-conflict"), status.conflictTripIds)
            assertEquals(2, status.pendingCount)
            assertNull(status.lastError)

            val logSize = remote.pushLog.size
            val second = repo.syncNow() as AppResult.Success
            assertEquals(logSize, remote.pushLog.size)
            assertEquals(0, second.value.pushedCount)
            assertEquals(setOf("trip-conflict"), second.value.conflictTripIds)
            assertTrue(remote.pushLog.none { it.contains("trip-conflict") && it != "trip-base:trip-conflict" })
            assertEquals("local edit", db.tripDao().getById("trip-conflict")!!.notes)
            assertEquals(
                SyncState.CONFLICT,
                db.tripDao().getById("trip-conflict")!!.toDomain().syncState,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun pushFailureMarksErrorResetsSyncingPreservesLastSuccessAndRetriesIdempotently() =
        runBlocking {
            val db = openMemoryDatabase()
            try {
                val remote = FakeSyncRemote()
                seedCommon(db, remote)
                val localTrip = trip(
                    id = "trip-z",
                    remoteUpdatedAt = null,
                )
                val localCatch = catchEntry(
                    id = "catch-fail",
                    tripId = "trip-z",
                    remoteUpdatedAt = null,
                )
                db.tripDao().upsert(localTrip.toEntity())
                db.catchEntryDao().upsert(localCatch.toEntity())

                val store = InMemorySyncStatusStore(initial = 500L)
                var now = 10_000L
                val repo = repository(db, membership(), remote, store, clock = { now })
                remote.failure = { key ->
                    if (key == "catch:catch-fail") AppError.Sync(SyncErrorCode.NETWORK) else null
                }

                val failed = repo.syncNow()
                assertTrue(failed is AppResult.Failure)
                assertEquals(
                    AppError.Sync(SyncErrorCode.NETWORK),
                    (failed as AppResult.Failure).error,
                )
                assertEquals(500L, store.lastSuccessfulSyncAt.first())
                assertEquals(SyncErrorCode.NETWORK, repo.observeSyncStatus().first().lastError)
                assertEquals(
                    SyncState.ERROR,
                    db.catchEntryDao().getById("catch-fail")!!.toDomain().syncState,
                )
                assertEquals(
                    SyncErrorCode.NETWORK,
                    db.catchEntryDao().getById("catch-fail")!!.toDomain().lastSyncError,
                )
                // Interrupted trip SYNCING state was reverted to PENDING, remote staged DRAFT exists once.
                val tripAfterFailure = db.tripDao().getById("trip-z")!!.toDomain()
                assertEquals(SyncState.PENDING, tripAfterFailure.syncState)
                assertNull(tripAfterFailure.lastSyncError)
                assertEquals(TripStatus.DRAFT, remote.trips["trip-z"]?.status)
                assertTrue(remote.catches.isEmpty())

                remote.failure = null
                now = 20_000L
                val retried = repo.syncNow() as AppResult.Success
                assertEquals(2, retried.value.pushedCount)
                assertEquals(0, retried.value.pendingCount)
                assertEquals(20_000L, retried.value.completedAt)
                assertEquals(20_000L, store.lastSuccessfulSyncAt.first())
                assertNull(repo.observeSyncStatus().first().lastError)
                assertEquals(1, remote.trips.size)
                assertEquals(1, remote.catches.size)
                assertEquals(
                    SyncState.CLEAN,
                    db.tripDao().getById("trip-z")!!.toDomain().syncState,
                )
                assertEquals(
                    SyncState.CLEAN,
                    db.catchEntryDao().getById("catch-fail")!!.toDomain().syncState,
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun pullFailureLeavesLocalAndLastSuccessUntouchedAndPreconditionsAreEnforced() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            val cleanVessel = vessel(
                id = "vessel-clean",
                name = "Local Boat",
                syncState = SyncState.CLEAN,
            )
            db.vesselDao().upsert(cleanVessel.toEntity())
            remote.vessels[cleanVessel.id] = remoteCopy(cleanVessel, 1_000L)
            remote.pullFailure = AppError.Sync(SyncErrorCode.FORBIDDEN)

            val store = InMemorySyncStatusStore(initial = 500L)
            val repo = repository(db, membership(), remote, store, clock = { 30_000L })
            val result = repo.syncNow() as AppResult.Failure
            assertEquals(AppError.Sync(SyncErrorCode.FORBIDDEN), result.error)
            assertEquals(500L, store.lastSuccessfulSyncAt.first())
            assertEquals(SyncErrorCode.FORBIDDEN, repo.observeSyncStatus().first().lastError)
            assertEquals("Local Boat", db.vesselDao().getById("vessel-clean")?.name)

            // Precondition: missing membership -> PermissionDenied, last success unchanged.
            val noMembership = repository(db, null, remote, store, clock = { 40_000L }, userId = "captain-1")
            val denied = noMembership.syncNow() as AppResult.Failure
            assertEquals(AppError.PermissionDenied, denied.error)
            assertEquals(500L, store.lastSuccessfulSyncAt.first())

            // Precondition: unauthenticated session -> AuthenticationRequired.
            val unauthDb = openMemoryDatabase()
            try {
                val unauthStore = InMemorySyncStatusStore(initial = 500L)
                val unauth = RoomSyncRepository(
                    database = unauthDb,
                    authRepository = FakeAuthRepository(
                        FakeCatchLogStore(initialSession = SessionState.Unauthenticated),
                    ),
                    membershipProvider = TestMembershipProvider(membership()),
                    remote = remote,
                    transactionRunner = RoomTransactionRunner(unauthDb),
                    statusStore = unauthStore,
                    clock = { 30_000L },
                )
                assertEquals(
                    AppError.AuthenticationRequired,
                    (unauth.syncNow() as AppResult.Failure).error,
                )
                assertEquals(500L, unauthStore.lastSuccessfulSyncAt.first())
            } finally {
                unauthDb.close()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun mergePreservesDirtyRowsMarksConflictScopesAndNeverInfersDeletion() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.vesselDao().upsert(
                vessel(id = "vessel-1", name = "Seed Boat", syncState = SyncState.CLEAN)
                    .toEntity(),
            )
            val localDirtyChanged = vessel(
                id = "vessel-dirty-changed",
                name = "Local Dirty",
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            val localDirtySameTimestamp = vessel(
                id = "vessel-dirty-same",
                name = "Local Pending",
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            val localCleanOld = vessel(
                id = "vessel-clean-old",
                name = "Old",
                syncState = SyncState.CLEAN,
                remoteUpdatedAt = 1_000L,
            )
            val localCleanAbsent = vessel(
                id = "vessel-absent",
                name = "Keep Me",
                syncState = SyncState.CLEAN,
            )
            listOf(localDirtyChanged, localDirtySameTimestamp, localCleanOld, localCleanAbsent)
                .forEach { db.vesselDao().upsert(it.toEntity()) }

            val allowedTrip = trip(
                id = "trip-allowed",
                syncState = SyncState.CLEAN,
            )
            val otherCaptainTrip = trip(
                id = "trip-other-captain",
                captainId = "captain-2",
                syncState = SyncState.CLEAN,
            )
            val otherBusinessVessel = vessel(
                id = "vessel-other-business",
                businessId = "business-2",
                name = "Other",
                syncState = SyncState.CLEAN,
            )
            val allowedCatch = catchEntry(
                id = "catch-allowed",
                tripId = allowedTrip.id,
                syncState = SyncState.CLEAN,
            )
            val otherCaptainCatch = catchEntry(
                id = "catch-other-captain",
                tripId = otherCaptainTrip.id,
                syncState = SyncState.CLEAN,
            )

            val snapshot = RemoteSnapshot(
                vessels = listOf(
                    remoteCopy(localDirtyChanged.copy(name = "Remote Dirty"), 2_000L),
                    remoteCopy(localDirtySameTimestamp.copy(name = "Remote Same Ts"), 1_000L),
                    remoteCopy(localCleanOld.copy(name = "New"), 2_000L),
                    otherBusinessVessel,
                ),
                trips = listOf(
                    remoteCopy(allowedTrip, 2_000L),
                    remoteCopy(otherCaptainTrip, 2_000L),
                ),
                catches = listOf(
                    remoteCopy(allowedCatch, 2_000L),
                    remoteCopy(otherCaptainCatch, 2_000L),
                ),
            )
            val merger = SyncSnapshotMerger(db, clock = { 60_000L })
            RoomTransactionRunner(db).runInTransaction {
                merger.merge(snapshot, membership())
            }

            val dirtyChanged = db.vesselDao().getById(localDirtyChanged.id)!!.toDomain()
            assertEquals("Local Dirty", dirtyChanged.name)
            assertEquals(SyncState.CONFLICT, dirtyChanged.syncState)
            assertEquals(SyncErrorCode.CONFLICT, dirtyChanged.lastSyncError)

            val dirtySame = db.vesselDao().getById(localDirtySameTimestamp.id)!!.toDomain()
            assertEquals("Local Pending", dirtySame.name)
            assertEquals(SyncState.PENDING, dirtySame.syncState)

            val cleanOld = db.vesselDao().getById(localCleanOld.id)!!.toDomain()
            assertEquals("New", cleanOld.name)
            assertEquals(SyncState.CLEAN, cleanOld.syncState)
            assertEquals(2_000L, cleanOld.remoteUpdatedAt)
            assertEquals(60_000L, cleanOld.localUpdatedAt)

            assertEquals("Keep Me", db.vesselDao().getById(localCleanAbsent.id)?.name)
            assertNull(db.vesselDao().getById(otherBusinessVessel.id))
            assertNotNull(db.tripDao().getById("trip-allowed"))
            assertNull(db.tripDao().getById("trip-other-captain"))
            assertNotNull(db.catchEntryDao().getById("catch-allowed"))
            assertNull(db.catchEntryDao().getById("catch-other-captain"))
        } finally {
            db.close()
        }
    }

    @Test
    fun mergeRollsBackAtomicallyWhenSnapshotFailsMidTransaction() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            val localVessel = vessel(
                id = "vessel-1",
                name = "Old Vessel",
                syncState = SyncState.CLEAN,
            )
            db.vesselDao().upsert(localVessel.toEntity())
            remote.vessels[localVessel.id] = localVessel

            val invalidTrip = trip(
                id = "trip-broken",
                vesselId = "missing-vessel",
                syncState = SyncState.CLEAN,
                remoteUpdatedAt = 2_000L,
            )
            remote.snapshotOverride = RemoteSnapshot(
                profile = remote.profiles["captain-1"],
                business = remote.business,
                vessels = listOf(
                    remoteCopy(localVessel.copy(name = "Remote Vessel"), 2_000L),
                ),
                trips = listOf(invalidTrip),
            )
            val store = InMemorySyncStatusStore(initial = 500L)
            val repo = repository(db, membership(), remote, store, clock = { 70_000L })
            val result = repo.syncNow()
            assertEquals(AppResult.Failure(AppError.Sync(SyncErrorCode.UNKNOWN)), result)
            assertEquals(500L, store.lastSuccessfulSyncAt.first())
            assertEquals("Old Vessel", db.vesselDao().getById("vessel-1")?.name)
            assertNull(db.tripDao().getById("trip-broken"))
        } finally {
            db.close()
        }
    }

    @Test
    fun concurrentSyncNowIsRejectedAndStatusReflectsCompletion() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            val dirtyVessel = vessel(
                id = "vessel-1",
                name = "Concurrent Boat",
                remoteUpdatedAt = null,
            )
            db.vesselDao().upsert(dirtyVessel.toEntity())

            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            remote.beforePush = {
                entered.complete(Unit)
                release.await()
            }
            val store = InMemorySyncStatusStore(initial = 500L)
            val repo = repository(db, membership(), remote, store, clock = { 80_000L })

            val firstResult = CompletableDeferred<AppResult<SyncSummary>>()
            val job = launch(Dispatchers.IO) {
                firstResult.complete(repo.syncNow())
            }
            withTimeout(5_000L) { entered.await() }

            val running = repo.observeSyncStatus().first()
            assertTrue(running.isRunning)
            assertEquals(1, running.pendingCount)

            val second = repo.syncNow() as AppResult.Failure
            assertEquals(AppError.Sync(SyncErrorCode.UNKNOWN), second.error)
            assertEquals(1, remote.pushLog.size)

            release.complete(Unit)
            val first = withTimeout(5_000L) { firstResult.await() } as AppResult.Success
            job.join()
            assertEquals(1, first.value.pushedCount)
            assertEquals(1, remote.pushLog.size)
            assertEquals(1, remote.vessels.size)

            val finished = repo.observeSyncStatus().first()
            assertFalse(finished.isRunning)
            assertEquals(0, finished.pendingCount)
            assertEquals(80_000L, finished.lastSuccessfulSyncAt)
            assertNull(finished.lastError)
        } finally {
            db.close()
        }
    }

    @Test
    fun keepLocalConflictUpdatesBaseTimestampAndRetriesToOverwriteRemote() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            val localTrip = trip(
                id = "trip-conflict",
                notes = "local edit",
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            val localCatch = catchEntry(
                id = "catch-conflict",
                tripId = "trip-conflict",
                notes = "local catch edit",
                syncState = SyncState.PENDING,
                remoteUpdatedAt = 1_000L,
            )
            db.tripDao().upsert(localTrip.toEntity())
            db.catchEntryDao().upsert(localCatch.toEntity())
            remote.trips["trip-conflict"] = remoteCopy(
                trip(
                    id = "trip-conflict",
                    notes = "remote newer",
                    syncState = SyncState.CLEAN,
                ),
                remoteUpdatedAt = 2_000L,
            )
            remote.catches["catch-conflict"] = remoteCopy(
                catchEntry(
                    id = "catch-conflict",
                    tripId = "trip-conflict",
                    notes = "remote catch edit",
                    syncState = SyncState.CLEAN,
                ),
                remoteUpdatedAt = 2_000L,
            )
            val repo = repository(db, membership(), remote, clock = { 90_000L })

            val conflictPass = repo.syncNow() as AppResult.Success
            assertEquals(setOf("trip-conflict"), conflictPass.value.conflictTripIds)
            assertEquals(
                SyncState.CONFLICT,
                db.tripDao().getById("trip-conflict")!!.toDomain().syncState,
            )

            val resolved = repo.resolveTripConflict(
                "trip-conflict",
                ConflictResolution.KEEP_LOCAL,
            )
            assertTrue(resolved is AppResult.Success)
            val retryTrip = db.tripDao().getById("trip-conflict")!!.toDomain()
            val retryCatch = db.catchEntryDao().getById("catch-conflict")!!.toDomain()
            assertEquals(SyncState.PENDING, retryTrip.syncState)
            assertEquals(2_000L, retryTrip.remoteUpdatedAt)
            assertEquals("local edit", retryTrip.notes)
            assertEquals(SyncState.PENDING, retryCatch.syncState)
            assertEquals(2_000L, retryCatch.remoteUpdatedAt)
            assertEquals("local catch edit", retryCatch.notes)

            val retried = repo.syncNow() as AppResult.Success
            assertEquals(0, retried.value.pendingCount)
            assertTrue(retried.value.conflictTripIds.isEmpty())
            assertEquals("local edit", remote.trips["trip-conflict"]?.notes)
            assertEquals("local catch edit", remote.catches["catch-conflict"]?.notes)
            assertEquals(
                SyncState.CLEAN,
                db.tripDao().getById("trip-conflict")!!.toDomain().syncState,
            )
            assertEquals(
                SyncState.CLEAN,
                db.catchEntryDao().getById("catch-conflict")!!.toDomain().syncState,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun useServerReplacesOnlySelectedTripAndChildrenAndDiscardsLocalOnlyRows() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            db.tripDao().upsert(
                trip(
                    id = "trip-conflict",
                    notes = "local edit",
                    syncState = SyncState.CONFLICT,
                    remoteUpdatedAt = 1_000L,
                ).toEntity(),
            )
            db.catchEntryDao().upsert(
                catchEntry(
                    id = "catch-conflict",
                    tripId = "trip-conflict",
                    notes = "local catch edit",
                    syncState = SyncState.CONFLICT,
                    remoteUpdatedAt = 1_000L,
                ).toEntity(),
            )
            db.catchEntryDao().upsert(
                catchEntry(
                    id = "catch-local-only",
                    tripId = "trip-conflict",
                    notes = "local only",
                    syncState = SyncState.CONFLICT,
                    remoteUpdatedAt = null,
                ).toEntity(),
            )
            val otherTrip = trip(
                id = "trip-other",
                notes = "other trip",
                syncState = SyncState.CLEAN,
            )
            val otherCatch = catchEntry(
                id = "catch-other",
                tripId = "trip-other",
                notes = "other catch",
                syncState = SyncState.CLEAN,
            )
            db.tripDao().upsert(otherTrip.toEntity())
            db.catchEntryDao().upsert(otherCatch.toEntity())
            remote.trips["trip-conflict"] = remoteCopy(
                trip(
                    id = "trip-conflict",
                    notes = "remote newer",
                    syncState = SyncState.CLEAN,
                ),
                2_000L,
            )
            remote.catches["catch-conflict"] = remoteCopy(
                catchEntry(
                    id = "catch-conflict",
                    tripId = "trip-conflict",
                    notes = "remote catch edit",
                    syncState = SyncState.CLEAN,
                ),
                2_000L,
            )
            remote.trips["trip-other"] = remoteCopy(otherTrip, 1_000L)
            remote.catches["catch-other"] = remoteCopy(otherCatch, 1_000L)

            val repo = repository(db, membership(), remote, clock = { 95_000L })
            val result = repo.resolveTripConflict("trip-conflict", ConflictResolution.USE_SERVER)
            assertTrue(result is AppResult.Success)

            val replacedTrip = db.tripDao().getById("trip-conflict")!!.toDomain()
            assertEquals("remote newer", replacedTrip.notes)
            assertEquals(SyncState.CLEAN, replacedTrip.syncState)
            assertEquals(2_000L, replacedTrip.remoteUpdatedAt)
            val replacedCatch = db.catchEntryDao().getById("catch-conflict")!!.toDomain()
            assertEquals("remote catch edit", replacedCatch.notes)
            assertEquals(SyncState.CLEAN, replacedCatch.syncState)
            assertNull(db.catchEntryDao().getById("catch-local-only"))
            assertEquals("other trip", db.tripDao().getById("trip-other")?.notes)
            assertEquals("other catch", db.catchEntryDao().getById("catch-other")?.notes)
            assertEquals(
                SyncState.CLEAN,
                db.tripDao().getById("trip-other")!!.toDomain().syncState,
            )
            assertTrue(repo.observeSyncStatus().first().conflictTripIds.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun keepLocalIsBlockedForSubmittedServerOrRevokedPermissionWhileUseServerRestoresSubmitted() =
        runBlocking {
            val db = openMemoryDatabase()
            try {
                val remote = FakeSyncRemote()
                seedCommon(db, remote)
                val localConflict = trip(
                    id = "trip-conflict",
                    notes = "local edit",
                    syncState = SyncState.CONFLICT,
                    remoteUpdatedAt = 1_000L,
                )
                db.tripDao().upsert(localConflict.toEntity())
                remote.trips["trip-conflict"] = remoteCopy(
                    trip(
                        id = "trip-conflict",
                        notes = "remote submitted",
                        status = TripStatus.SUBMITTED,
                        submittedAt = 2_000L,
                        syncState = SyncState.CLEAN,
                    ),
                    remoteUpdatedAt = 2_000L,
                )
                val repo = repository(db, membership(), remote, clock = { 96_000L })

                assertEquals(
                    AppError.InvalidTripState(TripStatus.SUBMITTED, TripOperation.EDIT_TRIP),
                    (repo.resolveTripConflict("trip-conflict", ConflictResolution.KEEP_LOCAL)
                        as AppResult.Failure).error,
                )
                val stillConflict = db.tripDao().getById("trip-conflict")!!.toDomain()
                assertEquals(SyncState.CONFLICT, stillConflict.syncState)
                assertEquals("local edit", stillConflict.notes)

                assertTrue(
                    repo.resolveTripConflict("trip-conflict", ConflictResolution.USE_SERVER)
                        is AppResult.Success,
                )
                val restored = db.tripDao().getById("trip-conflict")!!.toDomain()
                assertEquals(TripStatus.SUBMITTED, restored.status)
                assertEquals("remote submitted", restored.notes)
                assertEquals(SyncState.CLEAN, restored.syncState)
                assertTrue(repo.observeSyncStatus().first().conflictTripIds.isEmpty())

                // Server permission revoked: neither Keep local nor Use server may import/overwrite.
                db.tripDao().upsert(
                    restored.copy(
                        notes = "local again",
                        syncState = SyncState.CONFLICT,
                        remoteUpdatedAt = 2_000L,
                    ).toEntity(),
                )
                remote.trips["trip-conflict"] = remoteCopy(
                    trip(
                        id = "trip-conflict",
                        captainId = "captain-2",
                        notes = "other captain now",
                        syncState = SyncState.CLEAN,
                    ),
                    remoteUpdatedAt = 3_000L,
                )
                assertEquals(
                    AppError.PermissionDenied,
                    (repo.resolveTripConflict("trip-conflict", ConflictResolution.KEEP_LOCAL)
                        as AppResult.Failure).error,
                )
                assertEquals(
                    AppError.PermissionDenied,
                    (repo.resolveTripConflict("trip-conflict", ConflictResolution.USE_SERVER)
                        as AppResult.Failure).error,
                )
                val stillLocal = db.tripDao().getById("trip-conflict")!!.toDomain()
                assertEquals("local again", stillLocal.notes)
                assertEquals(SyncState.CONFLICT, stillLocal.syncState)
            } finally {
                db.close()
            }
        }

    @Test
    fun resolveRequiresAssignedCaptainExistingConflictAndPullFailurePreservesState() = runBlocking {
        val db = openMemoryDatabase()
        try {
            val remote = FakeSyncRemote()
            seedCommon(db, remote)
            val localConflict = trip(
                id = "trip-conflict",
                notes = "local edit",
                syncState = SyncState.CONFLICT,
                remoteUpdatedAt = 1_000L,
            )
            db.tripDao().upsert(localConflict.toEntity())
            remote.trips["trip-conflict"] = remoteCopy(
                trip(
                    id = "trip-conflict",
                    notes = "remote newer",
                    syncState = SyncState.CLEAN,
                ),
                2_000L,
            )

            val ownerRepo = repository(
                db,
                membership(role = UserRole.OWNER, userId = "owner-1"),
                remote,
            )
            assertEquals(
                AppError.PermissionDenied,
                (ownerRepo.resolveTripConflict("trip-conflict", ConflictResolution.KEEP_LOCAL)
                    as AppResult.Failure).error,
            )
            val otherCaptainRepo = repository(
                db,
                membership(userId = "captain-2"),
                remote,
            )
            assertEquals(
                AppError.NotFound,
                (otherCaptainRepo.resolveTripConflict("trip-conflict", ConflictResolution.KEEP_LOCAL)
                    as AppResult.Failure).error,
            )

            val repo = repository(db, membership(), remote)
            val cleanTrip = trip(id = "trip-clean", syncState = SyncState.CLEAN)
            db.tripDao().upsert(cleanTrip.toEntity())
            remote.trips[cleanTrip.id] = remoteCopy(cleanTrip, 1_000L)
            assertEquals(
                AppError.NotFound,
                (repo.resolveTripConflict("trip-clean", ConflictResolution.KEEP_LOCAL)
                    as AppResult.Failure).error,
            )

            remote.pullFailure = AppError.Sync(SyncErrorCode.FORBIDDEN)
            assertEquals(
                AppError.Sync(SyncErrorCode.FORBIDDEN),
                (repo.resolveTripConflict("trip-conflict", ConflictResolution.KEEP_LOCAL)
                    as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Sync(SyncErrorCode.FORBIDDEN),
                (repo.resolveTripConflict("trip-conflict", ConflictResolution.USE_SERVER)
                    as AppResult.Failure).error,
            )
            val untouched = db.tripDao().getById("trip-conflict")!!.toDomain()
            assertEquals("local edit", untouched.notes)
            assertEquals(SyncState.CONFLICT, untouched.syncState)
            assertEquals(1_000L, untouched.remoteUpdatedAt)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-sync-test-"
    }
}
