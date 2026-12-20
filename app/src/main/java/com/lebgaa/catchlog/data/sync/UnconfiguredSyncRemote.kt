package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult

/**
 * Placeholder-build remote: no network client exists without public Supabase settings,
 * so every sync operation reports NetworkRequired without discarding local data.
 */
class UnconfiguredSyncRemote : SyncRemote {
    private fun unavailable(): AppResult.Failure =
        AppResult.Failure(AppError.NetworkRequired)

    override suspend fun pushProfile(profile: UserProfile): AppResult<RemoteWriteResult<UserProfile>> =
        unavailable()

    override suspend fun pushVessel(vessel: Vessel): AppResult<RemoteWriteResult<Vessel>> =
        unavailable()

    override suspend fun pushTripBase(trip: Trip): AppResult<RemoteWriteResult<Trip>> =
        unavailable()

    override suspend fun pushTripStatus(
        tripId: String,
        targetStatus: TripStatus,
        expectedRemoteUpdatedAt: Long,
    ): AppResult<RemoteWriteResult<Trip>> = unavailable()

    override suspend fun pushTripTombstone(trip: Trip): AppResult<RemoteWriteResult<Trip>> =
        unavailable()

    override suspend fun pushCatch(entry: CatchEntry): AppResult<RemoteWriteResult<CatchEntry>> =
        unavailable()

    override suspend fun pushExpense(expense: Expense): AppResult<RemoteWriteResult<Expense>> =
        unavailable()

    override suspend fun pushSale(sale: Sale): AppResult<RemoteWriteResult<Sale>> =
        unavailable()

    override suspend fun pullAll(): AppResult<RemoteSnapshot> = unavailable()
}
