package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.data.local.toEntity
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel

/**
 * Applies one complete authorized remote snapshot to Room inside the caller's
 * transaction. Rules:
 * - clean local rows upsert idempotently from remote (including tombstones);
 * - dirty local rows are never overwritten: if the remote timestamp changed they
 *   are marked CONFLICT while preserving local data;
 * - rows absent from the snapshot are never deleted/inferred missing.
 */
class SyncSnapshotMerger(
    private val database: CatchLogDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun merge(snapshot: RemoteSnapshot, membership: ActiveMembership) {
        val now = clock()
        snapshot.profile
            ?.takeIf { it.id == membership.userId }
            ?.let { mergeProfile(it, now) }
        snapshot.business
            ?.takeIf { it.id == membership.businessId }
            ?.let { mergeBusiness(it, now) }

        snapshot.vessels
            .filter { it.businessId == membership.businessId }
            .forEach { mergeVessel(it, now) }

        val scopedTrips = snapshot.trips.filter { trip ->
            trip.businessId == membership.businessId &&
                (membership.role == UserRole.OWNER || trip.captainId == membership.userId)
        }
        scopedTrips.forEach { mergeTrip(it, now) }
        val allowedTripIds = scopedTrips.mapTo(mutableSetOf()) { it.id }

        snapshot.catches
            .filter { it.businessId == membership.businessId && it.tripId in allowedTripIds }
            .forEach { mergeCatch(it, now) }
        snapshot.expenses
            .filter { it.businessId == membership.businessId && it.tripId in allowedTripIds }
            .forEach { mergeExpense(it, now) }
        snapshot.sales
            .filter { it.businessId == membership.businessId && it.tripId in allowedTripIds }
            .forEach { mergeSale(it, now) }
    }

    private suspend fun mergeProfile(remote: UserProfile, now: Long) {
        val dao = database.profileDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameProfileContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private suspend fun mergeBusiness(remote: Business, now: Long) {
        val dao = database.businessDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameBusinessContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private suspend fun mergeVessel(remote: Vessel, now: Long) {
        val dao = database.vesselDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameVesselContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private suspend fun mergeTrip(remote: Trip, now: Long) {
        val dao = database.tripDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameTripContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private suspend fun mergeCatch(remote: CatchEntry, now: Long) {
        val dao = database.catchEntryDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameCatchContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private suspend fun mergeExpense(remote: Expense, now: Long) {
        val dao = database.expenseDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameExpenseContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private suspend fun mergeSale(remote: Sale, now: Long) {
        val dao = database.saleDao()
        val local = dao.getById(remote.id)?.toDomain()
        if (local == null) {
            dao.upsert(remote.cleanRemote(now).toEntity())
            return
        }
        if (local.syncState != SyncState.CLEAN) {
            if (remote.remoteUpdatedAt != local.remoteUpdatedAt) {
                dao.upsert(local.asConflict().toEntity())
            }
            return
        }
        if (!sameSaleContent(local, remote) || local.remoteUpdatedAt != remote.remoteUpdatedAt) {
            dao.upsert(remote.cleanRemote(now).toEntity())
        }
    }

    private fun UserProfile.cleanRemote(now: Long): UserProfile = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun Business.cleanRemote(now: Long): Business = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun Vessel.cleanRemote(now: Long): Vessel = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun Trip.cleanRemote(now: Long): Trip = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun CatchEntry.cleanRemote(now: Long): CatchEntry = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun Expense.cleanRemote(now: Long): Expense = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun Sale.cleanRemote(now: Long): Sale = copy(
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        localUpdatedAt = now,
        remoteUpdatedAt = remoteUpdatedAt ?: now,
    )

    private fun UserProfile.asConflict(): UserProfile =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    private fun Business.asConflict(): Business =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    private fun Vessel.asConflict(): Vessel =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    private fun Trip.asConflict(): Trip =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    private fun CatchEntry.asConflict(): CatchEntry =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    private fun Expense.asConflict(): Expense =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    private fun Sale.asConflict(): Sale =
        copy(syncState = SyncState.CONFLICT, lastSyncError = SyncErrorCode.CONFLICT)

    companion object {
        fun sameProfileContent(a: UserProfile, b: UserProfile): Boolean =
            a.contentKey() == b.contentKey()

        fun sameBusinessContent(a: Business, b: Business): Boolean =
            a.contentKey() == b.contentKey()

        fun sameVesselContent(a: Vessel, b: Vessel): Boolean =
            a.contentKey() == b.contentKey()

        fun sameTripContent(a: Trip, b: Trip): Boolean =
            a.contentKey() == b.contentKey()

        fun sameCatchContent(a: CatchEntry, b: CatchEntry): Boolean =
            a.contentKey() == b.contentKey()

        fun sameExpenseContent(a: Expense, b: Expense): Boolean =
            a.contentKey() == b.contentKey()

        fun sameSaleContent(a: Sale, b: Sale): Boolean =
            a.contentKey() == b.contentKey()

        private fun UserProfile.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )

        private fun Business.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )

        private fun Vessel.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )

        private fun Trip.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )

        private fun CatchEntry.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )

        private fun Expense.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )

        private fun Sale.contentKey() = copy(
            syncState = SyncState.CLEAN,
            lastSyncError = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
        )
    }
}
