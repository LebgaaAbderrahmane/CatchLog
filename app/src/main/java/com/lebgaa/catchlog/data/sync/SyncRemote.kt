package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppResult

/**
 * Outcome of an idempotent remote write.
 * - [Applied] carries the authoritative remote row after the insert/patch or an
 *   already-applied identical retry.
 * - [Conflict] means the remote row changed since the local expected version and
 *   its content differs from the local attempted write; the caller keeps local data
 *   and flags the record/trip for explicit CL-029 resolution.
 */
sealed interface RemoteWriteResult<out T> {
    data class Applied<T>(val record: T) : RemoteWriteResult<T>
    data class Conflict<T>(val record: T? = null) : RemoteWriteResult<T>
}

/** Complete authorized snapshot pulled from the remote for the current membership. */
data class RemoteSnapshot(
    val profile: UserProfile? = null,
    val business: Business? = null,
    val vessels: List<Vessel> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val catches: List<CatchEntry> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val sales: List<Sale> = emptyList(),
) {
    fun recordCount(): Int =
        (if (profile != null) 1 else 0) +
            (if (business != null) 1 else 0) +
            vessels.size + trips.size + catches.size + expenses.size + sales.size
}

/**
 * Remote boundary for CL-027 dirty-flag sync. The engine calls push methods in
 * dependency order, then [pullAll] for one full authorized snapshot.
 *
 * Implementations ignore local-only fields (`syncState`, `lastSyncError`,
 * `localUpdatedAt`) and treat the remote `updated_at` mapped into `remoteUpdatedAt`
 * as authoritative. A null `remoteUpdatedAt` on a local record requests an insert;
 * non-null requests an update expected to match that remote `updated_at`.
 */
interface SyncRemote {
    suspend fun pushProfile(profile: UserProfile): AppResult<RemoteWriteResult<UserProfile>>
    suspend fun pushVessel(vessel: Vessel): AppResult<RemoteWriteResult<Vessel>>

    /** Inserts a new trip as DRAFT or patches metadata without advancing status. */
    suspend fun pushTripBase(trip: Trip): AppResult<RemoteWriteResult<Trip>>

    /** Advances forward-only lifecycle status using the latest expected remote timestamp. */
    suspend fun pushTripStatus(
        tripId: String,
        targetStatus: TripStatus,
        expectedRemoteUpdatedAt: Long,
    ): AppResult<RemoteWriteResult<Trip>>

    /** Inserts or updates a Draft tombstone for a deleted local trip. */
    suspend fun pushTripTombstone(trip: Trip): AppResult<RemoteWriteResult<Trip>>

    suspend fun pushCatch(entry: CatchEntry): AppResult<RemoteWriteResult<CatchEntry>>
    suspend fun pushExpense(expense: Expense): AppResult<RemoteWriteResult<Expense>>
    suspend fun pushSale(sale: Sale): AppResult<RemoteWriteResult<Sale>>

    /** Full authorized pull with no cursor, incremental filter, or pagination. */
    suspend fun pullAll(): AppResult<RemoteSnapshot>
}
