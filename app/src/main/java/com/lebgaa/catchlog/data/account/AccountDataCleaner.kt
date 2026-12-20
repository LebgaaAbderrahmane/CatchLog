package com.lebgaa.catchlog.data.account

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.domain.common.TransactionRunner
import com.lebgaa.catchlog.data.sync.SyncStatusStore
import com.lebgaa.catchlog.workers.SyncScheduler

/** Clears only the deleted account's local cache and queued account work after server confirmation. */
interface AccountDataCleaner {
    suspend fun clearAccount(userId: String)
}

object NoOpAccountDataCleaner : AccountDataCleaner {
    override suspend fun clearAccount(userId: String) = Unit
}

class RoomAccountDataCleaner(
    private val database: CatchLogDatabase,
    private val transactionRunner: TransactionRunner,
    private val statusStore: SyncStatusStore,
    private val syncScheduler: SyncScheduler,
) : AccountDataCleaner {

    override suspend fun clearAccount(userId: String) {
        syncScheduler.cancel(userId)
        transactionRunner.runInTransaction {
            database.catchEntryDao().clear()
            database.expenseDao().clear()
            database.saleDao().clear()
            database.tripDao().clear()
            database.vesselDao().clear()
            database.businessDao().clear()
            database.profileDao().clear()
        }
        statusStore.clearLastSuccessfulSyncAt()
    }
}
