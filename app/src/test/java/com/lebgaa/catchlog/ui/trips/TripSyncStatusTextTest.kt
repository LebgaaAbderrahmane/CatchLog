package com.lebgaa.catchlog.ui.trips

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.SyncState
import org.junit.Assert.assertEquals
import org.junit.Test

class TripSyncStatusTextTest {
    @Test
    fun mapsEverySyncStateToHonestLocalOrCloudLabel() {
        assertEquals(R.string.trip_sync_clean, TripSyncStatusText.labelRes(SyncState.CLEAN))
        assertEquals(R.string.trip_sync_pending, TripSyncStatusText.labelRes(SyncState.PENDING))
        assertEquals(R.string.trip_sync_syncing, TripSyncStatusText.labelRes(SyncState.SYNCING))
        assertEquals(R.string.trip_sync_error, TripSyncStatusText.labelRes(SyncState.ERROR))
        assertEquals(R.string.trip_sync_conflict, TripSyncStatusText.labelRes(SyncState.CONFLICT))
    }
}
