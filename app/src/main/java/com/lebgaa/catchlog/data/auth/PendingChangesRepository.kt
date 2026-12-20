package com.lebgaa.catchlog.data.auth

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Provides the local count of dirty records for logout warnings and later sync UI.
 */
interface PendingChangesRepository {
    fun observePendingCount(): Flow<Int>
}

class RoomPendingChangesRepository(
    private val database: CatchLogDatabase,
) : PendingChangesRepository {
    override fun observePendingCount(): Flow<Int> =
        database.pendingChangesDao().observePendingCount()
}
