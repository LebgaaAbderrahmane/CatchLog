package com.lebgaa.catchlog.ui.trips

import androidx.annotation.StringRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.SyncState

/** Honest local-vs-cloud label; never implies cloud confirmation while a row is dirty. */
object TripSyncStatusText {
    @StringRes
    fun labelRes(syncState: SyncState): Int = when (syncState) {
        SyncState.CLEAN -> R.string.trip_sync_clean
        SyncState.PENDING -> R.string.trip_sync_pending
        SyncState.SYNCING -> R.string.trip_sync_syncing
        SyncState.ERROR -> R.string.trip_sync_error
        SyncState.CONFLICT -> R.string.trip_sync_conflict
    }
}
