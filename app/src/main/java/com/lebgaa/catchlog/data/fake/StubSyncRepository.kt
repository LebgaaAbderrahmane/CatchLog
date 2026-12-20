package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Configurable sync repository for UI/worker tests and demos. */
class StubSyncRepository(
    initialStatus: SyncStatus = SyncStatus(),
) : SyncRepository {
    val status = MutableStateFlow(initialStatus)
    var result: AppResult<SyncSummary> = AppResult.Success(
        SyncSummary(
            pushedCount = 0,
            pulledCount = 0,
            pendingCount = 0,
            conflictTripIds = emptySet(),
            completedAt = 1L,
        ),
    )
    var onSync: (suspend () -> AppResult<SyncSummary>)? = null
    var onResolveConflict: (suspend (String, ConflictResolution) -> AppResult<Unit>)? = null
    var syncCalls: Int = 0
        private set
    var resolveCalls: Int = 0
        private set
    var lastResolvedTripId: String? = null
        private set
    var lastResolution: ConflictResolution? = null
        private set

    override fun observeSyncStatus(): Flow<SyncStatus> = status

    override suspend fun syncNow(): AppResult<SyncSummary> {
        syncCalls += 1
        return onSync?.invoke() ?: result
    }

    override suspend fun resolveTripConflict(
        tripId: String,
        resolution: ConflictResolution,
    ): AppResult<Unit> {
        resolveCalls += 1
        lastResolvedTripId = tripId
        lastResolution = resolution
        return onResolveConflict?.invoke(tripId, resolution)
            ?: AppResult.Failure(AppError.Unexpected)
    }
}
