package com.lebgaa.catchlog.data.account

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.data.sync.InMemorySyncStatusStore
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.workers.SyncScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomAccountDataCleanerTest {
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

    private class RecordingScheduler : SyncScheduler {
        val log = mutableListOf<String>()
        override fun schedule(accountKey: String) { log += "schedule:$accountKey" }
        override fun cancel(accountKey: String) { log += "cancel:$accountKey" }
    }

    @Test
    fun clearsAllLocalTablesStatusAndCancelsAccountWork() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, CatchLogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.profileDao().upsert(
                ProfileEntity(
                    id = "owner-1", fullName = "Owner", businessId = "business-1",
                    role = UserRole.OWNER, createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            db.businessDao().upsert(
                BusinessEntity(
                    id = "business-1", ownerId = "owner-1", name = "Business",
                    currencyCode = "DZD", createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            db.vesselDao().upsert(
                VesselEntity(
                    id = "vessel-1", businessId = "business-1", name = "Boat",
                    createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            db.tripDao().upsert(
                TripEntity(
                    id = "trip-1", businessId = "business-1",
                    tripReference = "TR-20261220-000001", vesselId = "vessel-1",
                    captainId = "owner-1", captainNameSnapshot = "Owner",
                    status = TripStatus.DRAFT, departureAt = 1_000L,
                    createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            db.catchEntryDao().upsert(
                CatchEntryEntity(
                    id = "catch-1", businessId = "business-1", tripId = "trip-1",
                    species = "Sardine", weightGrams = 1_000L,
                    createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            db.expenseDao().upsert(
                ExpenseEntity(
                    id = "expense-1", businessId = "business-1", tripId = "trip-1",
                    category = ExpenseCategory.FUEL, amountMinor = 1_000L,
                    incurredAt = 1_000L, createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            db.saleDao().upsert(
                SaleEntity(
                    id = "sale-1", businessId = "business-1", tripId = "trip-1",
                    species = "Sardine", weightGrams = 1_000L, totalAmountMinor = 2_000L,
                    soldAt = 1_000L, createdAt = 1L, localUpdatedAt = 1L,
                ),
            )
            val statusStore = InMemorySyncStatusStore(initial = 123_456L)
            val scheduler = RecordingScheduler()
            val cleaner = RoomAccountDataCleaner(
                database = db,
                transactionRunner = RoomTransactionRunner(db),
                statusStore = statusStore,
                syncScheduler = scheduler,
            )

            cleaner.clearAccount("owner-1")

            assertNull(db.profileDao().getById("owner-1"))
            assertNull(db.businessDao().getById("business-1"))
            assertNull(db.vesselDao().getById("vessel-1"))
            assertNull(db.tripDao().getById("trip-1"))
            assertNull(db.catchEntryDao().getById("catch-1"))
            assertNull(db.expenseDao().getById("expense-1"))
            assertNull(db.saleDao().getById("sale-1"))
            assertNull(statusStore.lastSuccessfulSyncAt.first())
            assertEquals(listOf("cancel:owner-1"), scheduler.log)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB_PREFIX = "catchlog-cleaner-test-"
    }
}
