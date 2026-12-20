package com.lebgaa.catchlog.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomReportRepositoryTest {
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
        role: UserRole = UserRole.OWNER,
        userId: String = "owner-1",
        businessId: String = "business-1",
    ) = ActiveMembership(userId = userId, businessId = businessId, role = role)

    private fun openMemoryDatabase(): CatchLogDatabase =
        Room.inMemoryDatabaseBuilder(context, CatchLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    private fun repository(
        db: CatchLogDatabase,
        provider: MembershipProvider,
    ) = RoomReportRepository(
        database = db,
        membershipProvider = provider,
        transactionRunner = RoomTransactionRunner(db),
    )

    private fun business(
        id: String = "business-1",
        currencyCode: String = "DZD",
    ) = BusinessEntity(
        id = id,
        ownerId = "owner-1",
        name = "Demo",
        currencyCode = currencyCode,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
    )

    private fun vessel(
        id: String = "vessel-1",
        businessId: String = "business-1",
        name: String = "Boat One",
    ) = VesselEntity(
        id = id,
        businessId = businessId,
        name = name,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
    )

    private fun trip(
        id: String = "trip-1",
        businessId: String = "business-1",
        captainId: String = "captain-1",
        vesselId: String = "vessel-1",
    ) = TripEntity(
        id = id,
        businessId = businessId,
        tripReference = "TR-19700101-${id.replace("-", "").take(6).uppercase().padEnd(6, 'X')}",
        vesselId = vesselId,
        captainId = captainId,
        captainNameSnapshot = "Captain One",
        status = TripStatus.DRAFT,
        departureAt = 10_000L,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        syncState = SyncState.CLEAN,
    )

    private fun catch(
        id: String,
        tripId: String = "trip-1",
        businessId: String = "business-1",
        weightGrams: Long,
        deletedAt: Long? = null,
    ) = CatchEntryEntity(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = "Sardine",
        weightGrams = weightGrams,
        createdAt = 2_000L,
        localUpdatedAt = 2_000L,
        deletedAt = deletedAt,
    )

    private fun expense(
        id: String,
        tripId: String = "trip-1",
        businessId: String = "business-1",
        amountMinor: Long,
        deletedAt: Long? = null,
    ) = ExpenseEntity(
        id = id,
        businessId = businessId,
        tripId = tripId,
        category = ExpenseCategory.FUEL,
        amountMinor = amountMinor,
        incurredAt = 2_000L,
        createdAt = 2_000L,
        localUpdatedAt = 2_000L,
        deletedAt = deletedAt,
    )

    private fun sale(
        id: String,
        tripId: String = "trip-1",
        businessId: String = "business-1",
        totalAmountMinor: Long,
        deletedAt: Long? = null,
    ) = SaleEntity(
        id = id,
        businessId = businessId,
        tripId = tripId,
        species = "Sardine",
        weightGrams = 1_000L,
        totalAmountMinor = totalAmountMinor,
        soldAt = 2_000L,
        createdAt = 2_000L,
        localUpdatedAt = 2_000L,
        deletedAt = deletedAt,
    )

    private suspend fun Channel<TripFinancialSummary>.awaitSummary(
        predicate: (TripFinancialSummary) -> Boolean,
    ): TripFinancialSummary = withTimeout(5_000L) {
        var value = receive()
        while (!predicate(value)) value = receive()
        value
    }

    @Test
    fun summaryAggregatesMultipleEntriesExcludeTombstonesAndUpdateReactively() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.businessDao().upsert(business())
            db.vesselDao().upsert(vessel())
            db.tripDao().upsert(trip())
            db.tripDao().upsert(trip(id = "trip-2"))
            db.catchEntryDao().upsert(catch("c1", weightGrams = 1_000L))
            db.catchEntryDao().upsert(catch("c2", weightGrams = 2_500L))
            db.catchEntryDao().upsert(catch("c3", weightGrams = 9_999L, deletedAt = 50L))
            db.catchEntryDao().upsert(catch("c4", tripId = "trip-2", weightGrams = 5_000L))
            db.expenseDao().upsert(expense("e1", amountMinor = 1_000L))
            db.expenseDao().upsert(expense("e2", amountMinor = 750L))
            db.expenseDao().upsert(expense("e3", amountMinor = 9_999L, deletedAt = 50L))
            db.saleDao().upsert(sale("s1", totalAmountMinor = 5_000L))
            db.saleDao().upsert(sale("s2", totalAmountMinor = 3_000L))
            db.saleDao().upsert(sale("s3", totalAmountMinor = 9_000L, deletedAt = 50L))

            val provider = TestMembershipProvider(membership())
            val repo = repository(db, provider)
            val channel = Channel<TripFinancialSummary>(Channel.UNLIMITED)
            val collectJob = launch {
                repo.observeTripSummary("trip-1").collect { channel.send(it) }
            }
            try {
                val initial = channel.awaitSummary { it.catchCount == 2 && it.saleCount == 2 }
                assertEquals("trip-1", initial.tripId)
                assertEquals("DZD", initial.currencyCode)
                assertEquals(8_000L, initial.totalRevenueMinor)
                assertEquals(1_750L, initial.totalOperatingCostMinor)
                assertEquals(6_250L, initial.estimatedResultMinor)
                assertEquals(2, initial.catchCount)
                assertEquals(2, initial.expenseCount)
                assertEquals(2, initial.saleCount)
                assertEquals(3_500L, initial.totalCatchWeightGrams)

                db.saleDao().upsert(sale("s1", totalAmountMinor = 5_000L).copy(deletedAt = 60L))
                db.expenseDao().upsert(expense("e4", amountMinor = 250L))
                val updated = channel.awaitSummary { it.saleCount == 1 && it.expenseCount == 3 }
                assertEquals(3_000L, updated.totalRevenueMinor)
                assertEquals(2_000L, updated.totalOperatingCostMinor)
                assertEquals(1_000L, updated.estimatedResultMinor)
            } finally {
                collectJob.cancel()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun summaryHandlesEmptyExpensesOnlyAndSalesOnlyStates() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.businessDao().upsert(business())
            db.vesselDao().upsert(vessel())
            db.tripDao().upsert(trip())
            val provider = TestMembershipProvider(membership())
            val repo = repository(db, provider)

            val empty = repo.observeTripSummary("trip-1").first()
            assertEquals("DZD", empty.currencyCode)
            assertEquals(0L, empty.totalRevenueMinor)
            assertEquals(0L, empty.totalOperatingCostMinor)
            assertEquals(0L, empty.estimatedResultMinor)
            assertEquals(0, empty.catchCount)
            assertEquals(0, empty.expenseCount)
            assertEquals(0, empty.saleCount)
            assertEquals(0L, empty.totalCatchWeightGrams)

            val expense = expense("e1", amountMinor = 1_500L)
            db.expenseDao().upsert(expense)
            val expensesOnly = repo.observeTripSummary("trip-1").first()
            assertEquals(0L, expensesOnly.totalRevenueMinor)
            assertEquals(1_500L, expensesOnly.totalOperatingCostMinor)
            assertEquals(-1_500L, expensesOnly.estimatedResultMinor)

            db.expenseDao().upsert(expense.copy(deletedAt = 60L))
            db.saleDao().upsert(sale("s1", totalAmountMinor = 2_000L))
            val salesOnly = repo.observeTripSummary("trip-1").first()
            assertEquals(2_000L, salesOnly.totalRevenueMinor)
            assertEquals(0L, salesOnly.totalOperatingCostMinor)
            assertEquals(2_000L, salesOnly.estimatedResultMinor)
            assertEquals(1, salesOnly.saleCount)
            assertEquals(0, salesOnly.expenseCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun snapshotContainsActiveEntriesVesselAndSummaryAndRespectsRoleScope() = runBlocking {
        val db = openMemoryDatabase()
        try {
            db.businessDao().upsert(business())
            db.vesselDao().upsert(vessel())
            db.tripDao().upsert(trip())
            db.catchEntryDao().upsert(catch("c1", weightGrams = 1_000L))
            db.catchEntryDao().upsert(catch("c2", weightGrams = 2_500L))
            db.catchEntryDao().upsert(catch("c3", weightGrams = 9_999L, deletedAt = 50L))
            db.expenseDao().upsert(expense("e1", amountMinor = 1_000L))
            db.saleDao().upsert(sale("s1", totalAmountMinor = 5_000L))
            db.saleDao().upsert(sale("s2", totalAmountMinor = 9_000L, deletedAt = 50L))

            val provider = TestMembershipProvider(membership(role = UserRole.OWNER, userId = "owner-1"))
            val repo = repository(db, provider)

            val ownerSnapshot = (repo.getTripReportSnapshot("trip-1") as AppResult.Success).value
            assertEquals("trip-1", ownerSnapshot.trip.id)
            assertEquals("Boat One", ownerSnapshot.vesselName)
            assertEquals(2, ownerSnapshot.entries.catches.size)
            assertEquals(1, ownerSnapshot.entries.expenses.size)
            assertEquals(1, ownerSnapshot.entries.sales.size)
            assertEquals(3_500L, ownerSnapshot.summary.totalCatchWeightGrams)
            assertEquals(4_000L, ownerSnapshot.summary.estimatedResultMinor)

            provider.state.value = membership(role = UserRole.CAPTAIN, userId = "captain-1")
            assertTrue(repo.getTripReportSnapshot("trip-1") is AppResult.Success)

            provider.state.value = membership(role = UserRole.CAPTAIN, userId = "captain-2")
            assertEquals(AppError.NotFound, (repo.getTripReportSnapshot("trip-1") as AppResult.Failure).error)
            assertEquals(0L, repo.observeTripSummary("trip-1").first().totalRevenueMinor)
            assertEquals(0, repo.observeTripSummary("trip-1").first().saleCount)

            provider.state.value = membership(role = UserRole.OWNER, userId = "owner-2", businessId = "business-2")
            assertEquals(AppError.NotFound, (repo.getTripReportSnapshot("trip-1") as AppResult.Failure).error)

            provider.state.value = null
            assertEquals(AppError.AuthenticationRequired, (repo.getTripReportSnapshot("trip-1") as AppResult.Failure).error)
            assertEquals(0, repo.observeTripSummary("trip-1").first().saleCount)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-report-test-"
    }
}
