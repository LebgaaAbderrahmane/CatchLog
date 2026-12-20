package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripReportSnapshot
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FakeReportRepository(
    private val store: FakeCatchLogStore,
) : ReportRepository {
    override fun observeTripSummary(tripId: String): Flow<TripFinancialSummary> = store.revision.map {
        summaryFor(tripId)
    }

    override suspend fun getTripReportSnapshot(tripId: String): AppResult<TripReportSnapshot> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        val trip = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        val entries = entriesFor(tripId)
        return AppResult.Success(
            TripReportSnapshot(
                trip = trip,
                vesselName = store.vessels.value.firstOrNull { it.id == trip.vesselId }?.name,
                entries = entries,
                summary = buildSummary(
                    tripId = tripId,
                    currencyCode = store.business.value?.currencyCode.orEmpty(),
                    entries = entries,
                ),
            ),
        )
    }

    private fun entriesFor(tripId: String): TripEntries = TripEntries(
        catches = store.catches.value
            .filter { it.tripId == tripId && it.deletedAt == null }
            .sortedWith(compareBy({ it.createdAt }, { it.id })),
        expenses = store.expenses.value
            .filter { it.tripId == tripId && it.deletedAt == null }
            .sortedWith(compareBy({ it.createdAt }, { it.id })),
        sales = store.sales.value
            .filter { it.tripId == tripId && it.deletedAt == null }
            .sortedWith(compareBy({ it.createdAt }, { it.id })),
    )

    private fun summaryFor(tripId: String): TripFinancialSummary {
        val entries = if (store.accessibleTrip(tripId) == null) TripEntries() else entriesFor(tripId)
        return buildSummary(
            tripId = tripId,
            currencyCode = store.business.value?.currencyCode.orEmpty(),
            entries = entries,
        )
    }

    private fun buildSummary(
        tripId: String,
        currencyCode: String,
        entries: TripEntries,
    ): TripFinancialSummary {
        val revenue = entries.sales.sumOf { it.totalAmountMinor }
        val costs = entries.expenses.sumOf { it.amountMinor }
        return TripFinancialSummary(
            tripId = tripId,
            currencyCode = currencyCode,
            totalRevenueMinor = revenue,
            totalOperatingCostMinor = costs,
            estimatedResultMinor = revenue - costs,
            catchCount = entries.catches.size,
            expenseCount = entries.expenses.size,
            saleCount = entries.sales.size,
            totalCatchWeightGrams = entries.catches.sumOf { it.weightGrams },
        )
    }
}

class FakeSyncRepository(
    private val store: FakeCatchLogStore,
) : SyncRepository {
    override fun observeSyncStatus(): Flow<SyncStatus> = store.revision.map {
        store.syncStatus.value.copy(
            pendingCount = store.pendingCount(),
            conflictTripIds = store.conflictTripIds(),
        )
    }

    override suspend fun syncNow(): AppResult<SyncSummary> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isOnline) {
            store.updateSyncStatus { it.copy(lastError = SyncErrorCode.NETWORK) }
            store.touch()
            return failure(AppError.NetworkRequired)
        }
        if (store.syncStatus.value.isRunning) {
            return failure(AppError.Sync(SyncErrorCode.UNKNOWN))
        }
        store.updateSyncStatus { it.copy(isRunning = true, lastError = null) }
        store.touch()
        val pushed = store.pendingCount() - store.conflictTripIds().size
        store.markSynced()
        val completedAt = store.now()
        store.updateSyncStatus {
            it.copy(
                isRunning = false,
                lastSuccessfulSyncAt = completedAt,
                lastError = null,
            )
        }
        store.touch()
        return AppResult.Success(
            SyncSummary(
                pushedCount = pushed.coerceAtLeast(0),
                pulledCount = 0,
                pendingCount = store.pendingCount(),
                conflictTripIds = store.conflictTripIds(),
                completedAt = completedAt,
            ),
        )
    }

    override suspend fun resolveTripConflict(
        tripId: String,
        resolution: ConflictResolution,
    ): AppResult<Unit> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isCaptain()) return failure(AppError.PermissionDenied)
        val trip = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        val hasConflict = trip.syncState == SyncState.CONFLICT ||
            store.catches.value.any { it.tripId == tripId && it.syncState == SyncState.CONFLICT } ||
            store.expenses.value.any { it.tripId == tripId && it.syncState == SyncState.CONFLICT } ||
            store.sales.value.any { it.tripId == tripId && it.syncState == SyncState.CONFLICT }
        if (!hasConflict) return failure(AppError.NotFound)

        if (resolution == ConflictResolution.KEEP_LOCAL && trip.status == TripStatus.SUBMITTED) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.EDIT_TRIP))
        }
        val target = if (resolution == ConflictResolution.KEEP_LOCAL) SyncState.PENDING else SyncState.CLEAN
        val now = store.now()
        store.trips.value = store.trips.value.map {
            if (it.id == tripId && it.syncState == SyncState.CONFLICT) {
                it.copy(syncState = target, lastSyncError = null, localUpdatedAt = now)
            } else it
        }
        store.catches.value = store.catches.value.map {
            if (it.tripId == tripId && it.syncState == SyncState.CONFLICT) {
                it.copy(syncState = target, lastSyncError = null, localUpdatedAt = now)
            } else it
        }
        store.expenses.value = store.expenses.value.map {
            if (it.tripId == tripId && it.syncState == SyncState.CONFLICT) {
                it.copy(syncState = target, lastSyncError = null, localUpdatedAt = now)
            } else it
        }
        store.sales.value = store.sales.value.map {
            if (it.tripId == tripId && it.syncState == SyncState.CONFLICT) {
                it.copy(syncState = target, lastSyncError = null, localUpdatedAt = now)
            } else it
        }
        store.touch()
        return AppResult.Success(Unit)
    }
}
