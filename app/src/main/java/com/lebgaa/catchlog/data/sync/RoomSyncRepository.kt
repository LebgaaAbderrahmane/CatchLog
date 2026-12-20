package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.data.local.toEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.common.TransactionRunner
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex

/**
 * Single dirty-flag sync engine (CL-027):
 * 1. push eligible dirty rows (PENDING/ERROR, never CONFLICT) in dependency order;
 * 2. full-pull the authorized remote snapshot (no cursor/pagination/filter);
 * 3. merge clean rows idempotently in one Room transaction while preserving dirty rows;
 * 4. persist UI-only lastSuccessfulSyncAt only after the complete pass succeeds.
 */
class RoomSyncRepository(
    private val database: CatchLogDatabase,
    private val authRepository: AuthRepository,
    private val membershipProvider: MembershipProvider,
    private val remote: SyncRemote,
    private val transactionRunner: TransactionRunner,
    private val statusStore: SyncStatusStore,
    private val clock: () -> Long = System::currentTimeMillis,
) : SyncRepository {
    private val mutex = Mutex()
    private val isRunning = MutableStateFlow(false)
    private val lastError = MutableStateFlow<SyncErrorCode?>(null)
    private val syncDao = database.syncDao()
    private val profileDao = database.profileDao()
    private val vesselDao = database.vesselDao()
    private val tripDao = database.tripDao()
    private val catchEntryDao = database.catchEntryDao()
    private val expenseDao = database.expenseDao()
    private val saleDao = database.saleDao()
    private val merger = SyncSnapshotMerger(database, clock)

    override fun observeSyncStatus(): Flow<SyncStatus> = combine(
        isRunning,
        lastError,
        database.pendingChangesDao().observePendingCount(),
        syncDao.observeConflictTripIds(),
        statusStore.lastSuccessfulSyncAt,
    ) { running, error, pendingCount, conflictIds, lastSuccessfulSyncAt ->
        SyncStatus(
            isRunning = running,
            pendingCount = pendingCount,
            conflictTripIds = conflictIds.toSet(),
            lastSuccessfulSyncAt = lastSuccessfulSyncAt,
            lastError = error,
        )
    }

    override suspend fun syncNow(): AppResult<SyncSummary> {
        if (!mutex.tryLock()) {
            return AppResult.Failure(AppError.Sync(SyncErrorCode.UNKNOWN))
        }
        isRunning.value = true
        lastError.value = null
        var activeMembership: ActiveMembership? = null
        try {
            val session = authRepository.observeSession().first()
            if (session !is SessionState.Authenticated) {
                lastError.value = SyncErrorCode.AUTH
                return AppResult.Failure(AppError.AuthenticationRequired)
            }
            val membership = membershipProvider.currentMembership()
            if (membership == null || membership.userId != session.userId) {
                lastError.value = SyncErrorCode.FORBIDDEN
                return AppResult.Failure(AppError.PermissionDenied)
            }
            activeMembership = membership
            return executePass(membership)
        } catch (abort: SyncAbort) {
            activeMembership?.let { membership ->
                try {
                    resetSyncing(membership)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // Best-effort reset; the next pass also resets stale SYNCING rows.
                }
            }
            lastError.value = abort.code
            return AppResult.Failure(AppError.Sync(abort.code))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            lastError.value = SyncErrorCode.UNKNOWN
            return AppResult.Failure(AppError.Sync(SyncErrorCode.UNKNOWN))
        } finally {
            isRunning.value = false
            mutex.unlock()
        }
    }

    override suspend fun resolveTripConflict(
        tripId: String,
        resolution: com.lebgaa.catchlog.domain.model.ConflictResolution,
    ): AppResult<Unit> {
        return try {
            val session = authRepository.observeSession().first()
            if (session !is SessionState.Authenticated) {
                return AppResult.Failure(AppError.AuthenticationRequired)
            }
            val membership = membershipProvider.currentMembership()
            if (membership == null || membership.userId != session.userId) {
                return AppResult.Failure(AppError.PermissionDenied)
            }
            if (membership.role != com.lebgaa.catchlog.domain.model.UserRole.CAPTAIN) {
                return AppResult.Failure(AppError.PermissionDenied)
            }
            val businessId = membership.businessId
            val localTrip = tripDao.getById(tripId)?.toDomain()
            if (
                localTrip == null ||
                localTrip.businessId != businessId ||
                localTrip.captainId != membership.userId
            ) {
                return AppResult.Failure(AppError.NotFound)
            }
            if (tripId !in syncDao.getConflictTripIds()) {
                return AppResult.Failure(AppError.NotFound)
            }
            when (resolution) {
                com.lebgaa.catchlog.domain.model.ConflictResolution.KEEP_LOCAL ->
                    resolveKeepLocal(membership, localTrip)

                com.lebgaa.catchlog.domain.model.ConflictResolution.USE_SERVER ->
                    resolveUseServer(membership, tripId)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            AppResult.Failure(AppError.Unexpected)
        }
    }

    private suspend fun resolveKeepLocal(
        membership: ActiveMembership,
        localTrip: Trip,
    ): AppResult<Unit> {
        val snapshot = when (val result = remote.pullAll()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val remoteTrip = snapshot.trips.firstOrNull {
            it.id == localTrip.id && it.businessId == membership.businessId
        } ?: return AppResult.Failure(AppError.NotFound)
        if (remoteTrip.captainId != membership.userId) {
            return AppResult.Failure(AppError.PermissionDenied)
        }
        val operation = if (localTrip.deletedAt != null) {
            TripOperation.DELETE_TRIP
        } else {
            TripOperation.EDIT_TRIP
        }
        if (remoteTrip.status == TripStatus.SUBMITTED) {
            return AppResult.Failure(AppError.InvalidTripState(TripStatus.SUBMITTED, operation))
        }
        if (localTrip.deletedAt != null && remoteTrip.status != TripStatus.DRAFT) {
            return AppResult.Failure(AppError.InvalidTripState(remoteTrip.status, operation))
        }
        if (remoteTrip.deletedAt != null && localTrip.deletedAt == null) {
            return AppResult.Failure(AppError.Conflict(localTrip.id))
        }

        val remoteCatches = snapshot.catches
            .filter { it.tripId == localTrip.id && it.businessId == membership.businessId }
            .associateBy { it.id }
        val remoteExpenses = snapshot.expenses
            .filter { it.tripId == localTrip.id && it.businessId == membership.businessId }
            .associateBy { it.id }
        val remoteSales = snapshot.sales
            .filter { it.tripId == localTrip.id && it.businessId == membership.businessId }
            .associateBy { it.id }

        transactionRunner.runInTransaction {
            val now = clock()
            val currentTrip = tripDao.getById(localTrip.id)?.toDomain()
            if (currentTrip != null && currentTrip.syncState == SyncState.CONFLICT) {
                val forwardStatus = if (
                    currentTrip.deletedAt == null &&
                    currentTrip.status == TripStatus.DRAFT &&
                    remoteTrip.status == TripStatus.ACTIVE
                ) {
                    TripStatus.ACTIVE
                } else {
                    currentTrip.status
                }
                tripDao.upsert(
                    currentTrip.copy(
                        status = forwardStatus,
                        remoteUpdatedAt = remoteTrip.remoteUpdatedAt ?: currentTrip.remoteUpdatedAt,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ).toEntity(),
                )
            }
            syncDao.getConflictCatchEntriesForTrip(localTrip.id).forEach { row ->
                catchEntryDao.upsert(
                    row.copy(
                        remoteUpdatedAt = remoteCatches[row.id]?.remoteUpdatedAt ?: row.remoteUpdatedAt,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ),
                )
            }
            syncDao.getConflictExpensesForTrip(localTrip.id).forEach { row ->
                expenseDao.upsert(
                    row.copy(
                        remoteUpdatedAt = remoteExpenses[row.id]?.remoteUpdatedAt ?: row.remoteUpdatedAt,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ),
                )
            }
            syncDao.getConflictSalesForTrip(localTrip.id).forEach { row ->
                saleDao.upsert(
                    row.copy(
                        remoteUpdatedAt = remoteSales[row.id]?.remoteUpdatedAt ?: row.remoteUpdatedAt,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ),
                )
            }
        }
        return AppResult.Success(Unit)
    }

    private suspend fun resolveUseServer(
        membership: ActiveMembership,
        tripId: String,
    ): AppResult<Unit> {
        val snapshot = when (val result = remote.pullAll()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val remoteTrip = snapshot.trips.firstOrNull {
            it.id == tripId && it.businessId == membership.businessId
        } ?: return AppResult.Failure(AppError.NotFound)
        if (remoteTrip.captainId != membership.userId) {
            return AppResult.Failure(AppError.PermissionDenied)
        }
        val remoteCatches = snapshot.catches.filter {
            it.tripId == tripId && it.businessId == membership.businessId
        }
        val remoteExpenses = snapshot.expenses.filter {
            it.tripId == tripId && it.businessId == membership.businessId
        }
        val remoteSales = snapshot.sales.filter {
            it.tripId == tripId && it.businessId == membership.businessId
        }
        transactionRunner.runInTransaction {
            val now = clock()
            syncDao.deleteCatchEntriesForTrip(tripId)
            syncDao.deleteExpensesForTrip(tripId)
            syncDao.deleteSalesForTrip(tripId)
            syncDao.deleteTripById(tripId)
            tripDao.upsert(
                remoteTrip.copy(
                    syncState = SyncState.CLEAN,
                    lastSyncError = null,
                    localUpdatedAt = now,
                    remoteUpdatedAt = remoteTrip.remoteUpdatedAt ?: now,
                ).toEntity(),
            )
            remoteCatches.forEach { entry ->
                catchEntryDao.upsert(
                    entry.copy(
                        syncState = SyncState.CLEAN,
                        lastSyncError = null,
                        localUpdatedAt = now,
                        remoteUpdatedAt = entry.remoteUpdatedAt ?: now,
                    ).toEntity(),
                )
            }
            remoteExpenses.forEach { entry ->
                expenseDao.upsert(
                    entry.copy(
                        syncState = SyncState.CLEAN,
                        lastSyncError = null,
                        localUpdatedAt = now,
                        remoteUpdatedAt = entry.remoteUpdatedAt ?: now,
                    ).toEntity(),
                )
            }
            remoteSales.forEach { entry ->
                saleDao.upsert(
                    entry.copy(
                        syncState = SyncState.CLEAN,
                        lastSyncError = null,
                        localUpdatedAt = now,
                        remoteUpdatedAt = entry.remoteUpdatedAt ?: now,
                    ).toEntity(),
                )
            }
        }
        return AppResult.Success(Unit)
    }

    private suspend fun executePass(membership: ActiveMembership): AppResult<SyncSummary> {
        val businessId = membership.businessId
        resetSyncing(membership)
        var pushedCount = 0

        // 1. Profile edits.
        pushedCount += pushProfile(membership.userId)

        // 2. Vessel inserts/updates (tombstones run after dependent trip tombstones).
        val dirtyVessels = syncDao.getDirtyVessels(businessId).map { it.toDomain() }
        dirtyVessels
            .filter { it.deletedAt == null }
            .forEach { vessel -> pushedCount += pushVessel(vessel, businessId) }

        val dirtyTrips = syncDao.getDirtyTrips(businessId).map { it.toDomain() }
        val dirtyCatches = syncDao.getDirtyCatchEntries(businessId).map { it.toDomain() }
        val dirtyExpenses = syncDao.getDirtyExpenses(businessId).map { it.toDomain() }
        val dirtySales = syncDao.getDirtySales(businessId).map { it.toDomain() }
        val allTripsById = syncDao.getTripsForBusiness(businessId).associateBy { it.id }
        val neverSyncedTombstonedTripIds = dirtyTrips
            .filter { it.deletedAt != null && it.remoteUpdatedAt == null }
            .mapTo(mutableSetOf()) { it.id }
        val conflictedTripIds = mutableSetOf<String>()
        val remoteTripBase = mutableMapOf<String, Trip>()

        // 3. Trip upserts: insert new trips as DRAFT or patch metadata only.
        // Status advances only after children have been pushed (CL-026 staging rule).
        dirtyTrips
            .filter { it.deletedAt == null }
            .forEach { trip ->
                if (syncDao.markTripSyncing(trip.id, businessId) == 0) return@forEach
                val syncing = trip.copy(syncState = SyncState.SYNCING, lastSyncError = null)
                when (val result = remote.pushTripBase(syncing)) {
                    is AppResult.Failure -> {
                        val code = result.error.toSyncErrorCode()
                        persistTripErrorIfUnchanged(syncing, code)
                        throw SyncAbort(code)
                    }

                    is AppResult.Success -> when (val outcome = result.value) {
                        is RemoteWriteResult.Applied -> remoteTripBase[trip.id] = outcome.record
                        is RemoteWriteResult.Conflict -> {
                            markTripGroupConflict(trip.id, businessId)
                            conflictedTripIds += trip.id
                        }
                    }
                }
            }

        fun canPushEntry(tripId: String): Boolean =
            tripId !in neverSyncedTombstonedTripIds && tripId !in conflictedTripIds

        // 4. Entry upserts, then entry tombstones (children before parent trip tombstones).
        dirtyCatches.filter { it.deletedAt == null }.forEach { entry ->
            if (!canPushEntry(entry.tripId)) return@forEach
            when (pushCatchRecord(entry, businessId)) {
                EntryOutcome.PUSHED -> pushedCount += 1
                EntryOutcome.CONFLICT -> {
                    markTripGroupConflict(entry.tripId, businessId)
                    conflictedTripIds += entry.tripId
                }

                EntryOutcome.SKIPPED -> Unit
            }
        }
        dirtyExpenses.filter { it.deletedAt == null }.forEach { entry ->
            if (!canPushEntry(entry.tripId)) return@forEach
            when (pushExpenseRecord(entry, businessId)) {
                EntryOutcome.PUSHED -> pushedCount += 1
                EntryOutcome.CONFLICT -> {
                    markTripGroupConflict(entry.tripId, businessId)
                    conflictedTripIds += entry.tripId
                }

                EntryOutcome.SKIPPED -> Unit
            }
        }
        dirtySales.filter { it.deletedAt == null }.forEach { entry ->
            if (!canPushEntry(entry.tripId)) return@forEach
            when (pushSaleRecord(entry, businessId)) {
                EntryOutcome.PUSHED -> pushedCount += 1
                EntryOutcome.CONFLICT -> {
                    markTripGroupConflict(entry.tripId, businessId)
                    conflictedTripIds += entry.tripId
                }

                EntryOutcome.SKIPPED -> Unit
            }
        }
        dirtyCatches.filter { it.deletedAt != null }.forEach { entry ->
            if (!canPushEntry(entry.tripId)) return@forEach
            when (pushCatchRecord(entry, businessId)) {
                EntryOutcome.PUSHED -> pushedCount += 1
                EntryOutcome.CONFLICT -> {
                    markTripGroupConflict(entry.tripId, businessId)
                    conflictedTripIds += entry.tripId
                }

                EntryOutcome.SKIPPED -> Unit
            }
        }
        dirtyExpenses.filter { it.deletedAt != null }.forEach { entry ->
            if (!canPushEntry(entry.tripId)) return@forEach
            when (pushExpenseRecord(entry, businessId)) {
                EntryOutcome.PUSHED -> pushedCount += 1
                EntryOutcome.CONFLICT -> {
                    markTripGroupConflict(entry.tripId, businessId)
                    conflictedTripIds += entry.tripId
                }

                EntryOutcome.SKIPPED -> Unit
            }
        }
        dirtySales.filter { it.deletedAt != null }.forEach { entry ->
            if (!canPushEntry(entry.tripId)) return@forEach
            when (pushSaleRecord(entry, businessId)) {
                EntryOutcome.PUSHED -> pushedCount += 1
                EntryOutcome.CONFLICT -> {
                    markTripGroupConflict(entry.tripId, businessId)
                    conflictedTripIds += entry.tripId
                }

                EntryOutcome.SKIPPED -> Unit
            }
        }

        // Also cover dirty entries whose parent trip itself is clean.
        // Every dirty entry list above is complete for the current business, regardless of
        // whether its parent trip is dirty, so clean-parent entries were already handled.

        // 5. Advance trip lifecycle status after children are on the server.
        dirtyTrips
            .filter { it.deletedAt == null && it.id !in conflictedTripIds }
            .forEach { trip ->
                val base = remoteTripBase[trip.id] ?: return@forEach
                val syncing = trip.copy(syncState = SyncState.SYNCING, lastSyncError = null)
                val steps = when {
                    base.status == trip.status -> emptyList()
                    base.status == TripStatus.DRAFT && trip.status == TripStatus.ACTIVE ->
                        listOf(TripStatus.ACTIVE)

                    base.status == TripStatus.DRAFT && trip.status == TripStatus.SUBMITTED ->
                        listOf(TripStatus.ACTIVE, TripStatus.SUBMITTED)

                    base.status == TripStatus.ACTIVE && trip.status == TripStatus.SUBMITTED ->
                        listOf(TripStatus.SUBMITTED)

                    else -> null
                }
                if (steps == null) {
                    markTripGroupConflict(trip.id, businessId)
                    conflictedTripIds += trip.id
                    return@forEach
                }
                var currentRemote = base
                var conflict = false
                for (step in steps) {
                    val expected = currentRemote.remoteUpdatedAt
                        ?: throw SyncAbort(SyncErrorCode.UNKNOWN)
                    when (val result = remote.pushTripStatus(trip.id, step, expected)) {
                        is AppResult.Failure -> {
                            val code = result.error.toSyncErrorCode()
                            persistTripErrorIfUnchanged(syncing, code)
                            throw SyncAbort(code)
                        }

                        is AppResult.Success -> when (val outcome = result.value) {
                            is RemoteWriteResult.Applied -> currentRemote = outcome.record
                            is RemoteWriteResult.Conflict -> {
                                markTripGroupConflict(trip.id, businessId)
                                conflictedTripIds += trip.id
                                conflict = true
                            }
                        }
                    }
                    if (conflict) break
                }
                if (conflict) return@forEach
                persistTripCleanIfUnchanged(syncing, currentRemote)
                pushedCount += 1
            }

        // 6. Draft-trip tombstones (children already tombstoned in phase 4).
        dirtyTrips.filter { it.deletedAt != null }.forEach { trip ->
            if (trip.id in conflictedTripIds) return@forEach
            if (syncDao.markTripSyncing(trip.id, businessId) == 0) return@forEach
            val syncing = trip.copy(syncState = SyncState.SYNCING, lastSyncError = null)
            when (val result = remote.pushTripTombstone(syncing)) {
                is AppResult.Failure -> {
                    val code = result.error.toSyncErrorCode()
                    persistTripErrorIfUnchanged(syncing, code)
                    throw SyncAbort(code)
                }

                is AppResult.Success -> when (val outcome = result.value) {
                    is RemoteWriteResult.Applied -> {
                        persistTripCleanIfUnchanged(syncing, outcome.record)
                        pushedCount += 1
                        if (trip.id in neverSyncedTombstonedTripIds) {
                            markSkippedEntriesCleanForTrip(
                                tripId = trip.id,
                                catches = dirtyCatches,
                                expenses = dirtyExpenses,
                                sales = dirtySales,
                            )
                        }
                    }

                    is RemoteWriteResult.Conflict -> {
                        markTripGroupConflict(trip.id, businessId)
                        conflictedTripIds += trip.id
                    }
                }
            }
        }

        // 7. Vessel tombstones last, after any referencing Draft trip tombstones.
        dirtyVessels
            .filter { it.deletedAt != null }
            .forEach { vessel -> pushedCount += pushVessel(vessel, businessId) }

        // 8. Complete full pull and transactional merge.
        val snapshot = when (val result = remote.pullAll()) {
            is AppResult.Failure -> throw SyncAbort(result.error.toSyncErrorCode())
            is AppResult.Success -> result.value
        }
        try {
            transactionRunner.runInTransaction {
                merger.merge(snapshot, membership)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            throw SyncAbort(SyncErrorCode.UNKNOWN)
        }

        val completedAt = clock()
        statusStore.setLastSuccessfulSyncAt(completedAt)
        lastError.value = null
        val pendingCount = database.pendingChangesDao().observePendingCount().first()
        val conflictIds = syncDao.getConflictTripIds().toSet()
        return AppResult.Success(
            SyncSummary(
                pushedCount = pushedCount,
                pulledCount = snapshot.recordCount(),
                pendingCount = pendingCount,
                conflictTripIds = conflictIds,
                completedAt = completedAt,
            ),
        )
    }

    private suspend fun resetSyncing(membership: ActiveMembership) {
        transactionRunner.runInTransaction {
            syncDao.resetSyncingProfile(membership.userId)
            syncDao.resetSyncingVessels(membership.businessId)
            syncDao.resetSyncingTrips(membership.businessId)
            syncDao.resetSyncingCatchEntries(membership.businessId)
            syncDao.resetSyncingExpenses(membership.businessId)
            syncDao.resetSyncingSales(membership.businessId)
        }
    }

    private suspend fun pushProfile(userId: String): Int {
        val local = profileDao.getById(userId)?.toDomain() ?: return 0
        if (local.syncState != SyncState.PENDING && local.syncState != SyncState.ERROR) return 0
        if (syncDao.markProfileSyncing(userId) == 0) return 0
        val syncing = local.copy(syncState = SyncState.SYNCING, lastSyncError = null)
        return when (val result = remote.pushProfile(syncing)) {
            is AppResult.Failure -> {
                val code = result.error.toSyncErrorCode()
                persistProfileErrorIfUnchanged(syncing, code)
                throw SyncAbort(code)
            }

            is AppResult.Success -> when (val outcome = result.value) {
                is RemoteWriteResult.Applied -> {
                    persistProfileCleanIfUnchanged(syncing, outcome.record)
                    1
                }

                is RemoteWriteResult.Conflict -> {
                    persistProfileConflict(syncing)
                    0
                }
            }
        }
    }

    private suspend fun pushVessel(vessel: Vessel, businessId: String): Int {
        if (vessel.syncState != SyncState.PENDING && vessel.syncState != SyncState.ERROR) return 0
        if (syncDao.markVesselSyncing(vessel.id, businessId) == 0) return 0
        val syncing = vessel.copy(syncState = SyncState.SYNCING, lastSyncError = null)
        return when (val result = remote.pushVessel(syncing)) {
            is AppResult.Failure -> {
                val code = result.error.toSyncErrorCode()
                persistVesselErrorIfUnchanged(syncing, code)
                throw SyncAbort(code)
            }

            is AppResult.Success -> when (val outcome = result.value) {
                is RemoteWriteResult.Applied -> {
                    persistVesselCleanIfUnchanged(syncing, outcome.record)
                    1
                }

                is RemoteWriteResult.Conflict -> {
                    persistVesselConflict(syncing)
                    0
                }
            }
        }
    }

    private suspend fun pushCatchRecord(entry: CatchEntry, businessId: String): EntryOutcome {
        if (syncDao.markCatchSyncing(entry.id, businessId) == 0) return EntryOutcome.SKIPPED
        val syncing = entry.copy(syncState = SyncState.SYNCING, lastSyncError = null)
        return when (val result = remote.pushCatch(syncing)) {
            is AppResult.Failure -> {
                val code = result.error.toSyncErrorCode()
                persistCatchErrorIfUnchanged(syncing, code)
                throw SyncAbort(code)
            }

            is AppResult.Success -> when (val outcome = result.value) {
                is RemoteWriteResult.Applied -> {
                    persistCatchCleanIfUnchanged(syncing, outcome.record)
                    EntryOutcome.PUSHED
                }

                is RemoteWriteResult.Conflict -> EntryOutcome.CONFLICT
            }
        }
    }

    private suspend fun pushExpenseRecord(entry: Expense, businessId: String): EntryOutcome {
        if (syncDao.markExpenseSyncing(entry.id, businessId) == 0) return EntryOutcome.SKIPPED
        val syncing = entry.copy(syncState = SyncState.SYNCING, lastSyncError = null)
        return when (val result = remote.pushExpense(syncing)) {
            is AppResult.Failure -> {
                val code = result.error.toSyncErrorCode()
                persistExpenseErrorIfUnchanged(syncing, code)
                throw SyncAbort(code)
            }

            is AppResult.Success -> when (val outcome = result.value) {
                is RemoteWriteResult.Applied -> {
                    persistExpenseCleanIfUnchanged(syncing, outcome.record)
                    EntryOutcome.PUSHED
                }

                is RemoteWriteResult.Conflict -> EntryOutcome.CONFLICT
            }
        }
    }

    private suspend fun pushSaleRecord(entry: Sale, businessId: String): EntryOutcome {
        if (syncDao.markSaleSyncing(entry.id, businessId) == 0) return EntryOutcome.SKIPPED
        val syncing = entry.copy(syncState = SyncState.SYNCING, lastSyncError = null)
        return when (val result = remote.pushSale(syncing)) {
            is AppResult.Failure -> {
                val code = result.error.toSyncErrorCode()
                persistSaleErrorIfUnchanged(syncing, code)
                throw SyncAbort(code)
            }

            is AppResult.Success -> when (val outcome = result.value) {
                is RemoteWriteResult.Applied -> {
                    persistSaleCleanIfUnchanged(syncing, outcome.record)
                    EntryOutcome.PUSHED
                }

                is RemoteWriteResult.Conflict -> EntryOutcome.CONFLICT
            }
        }
    }

    private suspend fun markTripGroupConflict(tripId: String, businessId: String) {
        transactionRunner.runInTransaction {
            syncDao.markTripConflict(tripId, businessId)
            syncDao.markTripCatchConflicts(tripId, businessId)
            syncDao.markTripExpenseConflicts(tripId, businessId)
            syncDao.markTripSaleConflicts(tripId, businessId)
        }
    }

    private suspend fun markSkippedEntriesCleanForTrip(
        tripId: String,
        catches: List<CatchEntry>,
        expenses: List<Expense>,
        sales: List<Sale>,
    ) {
        catches.filter { it.tripId == tripId }.forEach { entry ->
            val current = catchEntryDao.getById(entry.id)?.toDomain() ?: return@forEach
            if (
                current.syncState != SyncState.CLEAN &&
                SyncSnapshotMerger.sameCatchContent(current, entry)
            ) {
                catchEntryDao.upsert(
                    current.copy(syncState = SyncState.CLEAN, lastSyncError = null).toEntity(),
                )
            }
        }
        expenses.filter { it.tripId == tripId }.forEach { entry ->
            val current = expenseDao.getById(entry.id)?.toDomain() ?: return@forEach
            if (
                current.syncState != SyncState.CLEAN &&
                SyncSnapshotMerger.sameExpenseContent(current, entry)
            ) {
                expenseDao.upsert(
                    current.copy(syncState = SyncState.CLEAN, lastSyncError = null).toEntity(),
                )
            }
        }
        sales.filter { it.tripId == tripId }.forEach { entry ->
            val current = saleDao.getById(entry.id)?.toDomain() ?: return@forEach
            if (
                current.syncState != SyncState.CLEAN &&
                SyncSnapshotMerger.sameSaleContent(current, entry)
            ) {
                saleDao.upsert(
                    current.copy(syncState = SyncState.CLEAN, lastSyncError = null).toEntity(),
                )
            }
        }
    }

    private suspend fun persistProfileCleanIfUnchanged(pushed: UserProfile, remote: UserProfile) {
        val dao = profileDao
        val current = dao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameProfileContent(current, pushed)) return
        dao.upsert(
            current.copy(
                remoteUpdatedAt = remote.remoteUpdatedAt ?: current.remoteUpdatedAt,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ).toEntity(),
        )
    }

    private suspend fun persistProfileErrorIfUnchanged(pushed: UserProfile, code: SyncErrorCode) {
        val dao = profileDao
        val current = dao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameProfileContent(current, pushed)) return
        dao.upsert(current.copy(syncState = SyncState.ERROR, lastSyncError = code).toEntity())
    }

    private suspend fun persistProfileConflict(pushed: UserProfile) {
        val dao = profileDao
        val current = dao.getById(pushed.id)?.toDomain() ?: return
        dao.upsert(
            current.copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)
                .toEntity(),
        )
    }

    private suspend fun persistVesselCleanIfUnchanged(pushed: Vessel, remote: Vessel) {
        val current = vesselDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameVesselContent(current, pushed)) return
        vesselDao.upsert(
            current.copy(
                remoteUpdatedAt = remote.remoteUpdatedAt ?: current.remoteUpdatedAt,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ).toEntity(),
        )
    }

    private suspend fun persistVesselErrorIfUnchanged(pushed: Vessel, code: SyncErrorCode) {
        val current = vesselDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameVesselContent(current, pushed)) return
        vesselDao.upsert(current.copy(syncState = SyncState.ERROR, lastSyncError = code).toEntity())
    }

    private suspend fun persistVesselConflict(pushed: Vessel) {
        val current = vesselDao.getById(pushed.id)?.toDomain() ?: return
        vesselDao.upsert(
            current.copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)
                .toEntity(),
        )
    }

    private suspend fun persistTripCleanIfUnchanged(pushed: Trip, remote: Trip) {
        val current = tripDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameTripContent(current, pushed)) return
        tripDao.upsert(
            current.copy(
                status = remote.status,
                submittedAt = remote.submittedAt ?: current.submittedAt,
                deletedAt = remote.deletedAt ?: current.deletedAt,
                remoteUpdatedAt = remote.remoteUpdatedAt ?: current.remoteUpdatedAt,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ).toEntity(),
        )
    }

    private suspend fun persistTripErrorIfUnchanged(pushed: Trip, code: SyncErrorCode) {
        val current = tripDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameTripContent(current, pushed)) return
        tripDao.upsert(current.copy(syncState = SyncState.ERROR, lastSyncError = code).toEntity())
    }

    private suspend fun persistCatchCleanIfUnchanged(pushed: CatchEntry, remote: CatchEntry) {
        val current = catchEntryDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameCatchContent(current, pushed)) return
        catchEntryDao.upsert(
            current.copy(
                remoteUpdatedAt = remote.remoteUpdatedAt ?: current.remoteUpdatedAt,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ).toEntity(),
        )
    }

    private suspend fun persistCatchErrorIfUnchanged(pushed: CatchEntry, code: SyncErrorCode) {
        val current = catchEntryDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameCatchContent(current, pushed)) return
        catchEntryDao.upsert(current.copy(syncState = SyncState.ERROR, lastSyncError = code).toEntity())
    }

    private suspend fun persistExpenseCleanIfUnchanged(pushed: Expense, remote: Expense) {
        val current = expenseDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameExpenseContent(current, pushed)) return
        expenseDao.upsert(
            current.copy(
                remoteUpdatedAt = remote.remoteUpdatedAt ?: current.remoteUpdatedAt,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ).toEntity(),
        )
    }

    private suspend fun persistExpenseErrorIfUnchanged(pushed: Expense, code: SyncErrorCode) {
        val current = expenseDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameExpenseContent(current, pushed)) return
        expenseDao.upsert(current.copy(syncState = SyncState.ERROR, lastSyncError = code).toEntity())
    }

    private suspend fun persistSaleCleanIfUnchanged(pushed: Sale, remote: Sale) {
        val current = saleDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameSaleContent(current, pushed)) return
        saleDao.upsert(
            current.copy(
                remoteUpdatedAt = remote.remoteUpdatedAt ?: current.remoteUpdatedAt,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
            ).toEntity(),
        )
    }

    private suspend fun persistSaleErrorIfUnchanged(pushed: Sale, code: SyncErrorCode) {
        val current = saleDao.getById(pushed.id)?.toDomain() ?: return
        if (!SyncSnapshotMerger.sameSaleContent(current, pushed)) return
        saleDao.upsert(current.copy(syncState = SyncState.ERROR, lastSyncError = code).toEntity())
    }

    private enum class EntryOutcome { PUSHED, CONFLICT, SKIPPED }

    private class SyncAbort(val code: SyncErrorCode) : Exception()
}
