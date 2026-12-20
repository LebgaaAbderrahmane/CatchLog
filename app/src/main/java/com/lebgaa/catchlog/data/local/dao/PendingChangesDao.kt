package com.lebgaa.catchlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Local pending-change counter used by logout warning flows.
 * Any syncState other than CLEAN counts as a dirty pending record.
 */
@Dao
interface PendingChangesDao {
    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM profiles WHERE sync_state != 'CLEAN') +
            (SELECT COUNT(*) FROM businesses WHERE sync_state != 'CLEAN') +
            (SELECT COUNT(*) FROM vessels WHERE sync_state != 'CLEAN') +
            (SELECT COUNT(*) FROM trips WHERE sync_state != 'CLEAN') +
            (SELECT COUNT(*) FROM catch_entries WHERE sync_state != 'CLEAN') +
            (SELECT COUNT(*) FROM expenses WHERE sync_state != 'CLEAN') +
            (SELECT COUNT(*) FROM sales WHERE sync_state != 'CLEAN')
        """,
    )
    fun observePendingCount(): Flow<Int>
}
