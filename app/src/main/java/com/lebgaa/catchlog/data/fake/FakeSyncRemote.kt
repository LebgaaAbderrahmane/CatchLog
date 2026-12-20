package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.data.sync.RemoteSnapshot
import com.lebgaa.catchlog.data.sync.RemoteWriteResult
import com.lebgaa.catchlog.data.sync.SyncRemote
import com.lebgaa.catchlog.data.sync.SyncSnapshotMerger
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult

/**
 * Deterministic in-memory remote for CL-027 engine tests and UI fakes.
 * Implements stable-UUID idempotent writes, expected remote timestamp checks,
 * staged DRAFT trip creation, RLS-like submitted entry freeze and tombstone cascades.
 */
class FakeSyncRemote : SyncRemote {
    val profiles = linkedMapOf<String, UserProfile>()
    val vessels = linkedMapOf<String, Vessel>()
    val trips = linkedMapOf<String, Trip>()
    val catches = linkedMapOf<String, CatchEntry>()
    val expenses = linkedMapOf<String, Expense>()
    val sales = linkedMapOf<String, Sale>()
    var business: Business? = null

    val pushLog = mutableListOf<String>()
    var pullCount = 0
    var nextTimestamp = 100_000L
    var failure: ((String) -> AppError?)? = null
    var pullFailure: AppError? = null
    var snapshotOverride: RemoteSnapshot? = null
    var afterPush: ((String) -> Unit)? = null
    var beforePush: (suspend (String) -> Unit)? = null

    override suspend fun pushProfile(profile: UserProfile): AppResult<RemoteWriteResult<UserProfile>> =
        push("profile:${profile.id}") {
            writeEntity(
                record = profile,
                existing = profiles[profile.id],
                expected = profile.remoteUpdatedAt,
                sameContent = SyncSnapshotMerger::sameProfileContent,
                withRemoteTimestamp = { record, ts ->
                    record.copy(remoteUpdatedAt = ts, syncState = SyncState.CLEAN, lastSyncError = null)
                },
                store = { profiles[it.id] = it },
            )
        }

    override suspend fun pushVessel(vessel: Vessel): AppResult<RemoteWriteResult<Vessel>> {
        val key = if (vessel.deletedAt != null) "vessel-tombstone:${vessel.id}" else "vessel:${vessel.id}"
        return push(key) {
            writeEntity(
                record = vessel,
                existing = vessels[vessel.id],
                expected = vessel.remoteUpdatedAt,
                sameContent = SyncSnapshotMerger::sameVesselContent,
                withRemoteTimestamp = { record, ts ->
                    record.copy(remoteUpdatedAt = ts, syncState = SyncState.CLEAN, lastSyncError = null)
                },
                store = { vessels[it.id] = it },
            )
        }
    }

    override suspend fun pushTripBase(trip: Trip): AppResult<RemoteWriteResult<Trip>> =
        push("trip-base:${trip.id}") {
            val existing = trips[trip.id]
            if (existing == null) {
                if (trip.remoteUpdatedAt != null) {
                    RemoteWriteResult.Conflict(null)
                } else {
                    val inserted = trip.copy(
                        status = TripStatus.DRAFT,
                        submittedAt = null,
                        deletedAt = null,
                        remoteUpdatedAt = nextTimestamp++,
                        syncState = SyncState.CLEAN,
                        lastSyncError = null,
                    )
                    trips[inserted.id] = inserted
                    RemoteWriteResult.Applied(inserted)
                }
            } else if (trip.remoteUpdatedAt == null) {
                if (!sameTripBaseContent(existing, trip) || existing.deletedAt != null) {
                    RemoteWriteResult.Conflict(existing)
                } else {
                    RemoteWriteResult.Applied(existing)
                }
            } else if (existing.remoteUpdatedAt != trip.remoteUpdatedAt) {
                if (!sameTripBaseContent(existing, trip) || existing.deletedAt != null) {
                    RemoteWriteResult.Conflict(existing)
                } else {
                    RemoteWriteResult.Applied(existing)
                }
            } else {
                val metadataSame = sameTripMetadata(existing, trip)
                if (metadataSame) {
                    RemoteWriteResult.Applied(existing)
                } else if (existing.status == TripStatus.SUBMITTED || existing.deletedAt != null) {
                    RemoteWriteResult.Conflict(existing)
                } else {
                    val updated = existing.copy(
                        vesselId = trip.vesselId,
                        departureAt = trip.departureAt,
                        returnAt = trip.returnAt,
                        generalArea = trip.generalArea,
                        notes = trip.notes,
                        remoteUpdatedAt = nextTimestamp++,
                    )
                    trips[updated.id] = updated
                    RemoteWriteResult.Applied(updated)
                }
            }
        }

    override suspend fun pushTripStatus(
        tripId: String,
        targetStatus: TripStatus,
        expectedRemoteUpdatedAt: Long,
    ): AppResult<RemoteWriteResult<Trip>> =
        push("trip-status:$tripId:${targetStatus.name}") {
            val existing = trips[tripId] ?: return@push RemoteWriteResult.Conflict(null)
            if (existing.remoteUpdatedAt != expectedRemoteUpdatedAt) {
                return@push if (existing.status == targetStatus) {
                    RemoteWriteResult.Applied(existing)
                } else {
                    RemoteWriteResult.Conflict(existing)
                }
            }
            when {
                existing.status == targetStatus -> RemoteWriteResult.Applied(existing)

                existing.status == TripStatus.DRAFT && targetStatus == TripStatus.ACTIVE -> {
                    val updated = existing.copy(
                        status = TripStatus.ACTIVE,
                        remoteUpdatedAt = nextTimestamp++,
                    )
                    trips[tripId] = updated
                    RemoteWriteResult.Applied(updated)
                }

                existing.status == TripStatus.ACTIVE && targetStatus == TripStatus.SUBMITTED -> {
                    val hasCatch = catches.values.any {
                        it.tripId == tripId && it.deletedAt == null
                    }
                    val hasSale = sales.values.any {
                        it.tripId == tripId && it.deletedAt == null
                    }
                    if (!hasCatch || !hasSale) {
                        return@push RemoteWriteResult.Conflict(existing)
                    }
                    val ts = nextTimestamp++
                    val updated = existing.copy(
                        status = TripStatus.SUBMITTED,
                        submittedAt = ts,
                        remoteUpdatedAt = ts,
                    )
                    trips[tripId] = updated
                    RemoteWriteResult.Applied(updated)
                }

                else -> RemoteWriteResult.Conflict(existing)
            }
        }

    override suspend fun pushTripTombstone(trip: Trip): AppResult<RemoteWriteResult<Trip>> =
        push("trip-tombstone:${trip.id}") {
            val existing = trips[trip.id]
            val deletedAt = trip.deletedAt ?: return@push RemoteWriteResult.Conflict(existing)
            if (existing == null) {
                if (trip.remoteUpdatedAt != null) {
                    RemoteWriteResult.Conflict(null)
                } else {
                    val inserted = trip.copy(
                        status = TripStatus.DRAFT,
                        submittedAt = null,
                        deletedAt = deletedAt,
                        remoteUpdatedAt = nextTimestamp++,
                        syncState = SyncState.CLEAN,
                        lastSyncError = null,
                    )
                    trips[inserted.id] = inserted
                    cascadeTripTombstone(inserted.id, deletedAt)
                    RemoteWriteResult.Applied(inserted)
                }
            } else if (trip.remoteUpdatedAt == null || existing.remoteUpdatedAt != trip.remoteUpdatedAt) {
                if (existing.deletedAt == deletedAt && sameTripBaseContent(existing, trip)) {
                    RemoteWriteResult.Applied(existing)
                } else {
                    RemoteWriteResult.Conflict(existing)
                }
            } else if (existing.deletedAt == deletedAt && sameTripMetadata(existing, trip)) {
                RemoteWriteResult.Applied(existing)
            } else if (existing.status != TripStatus.DRAFT) {
                RemoteWriteResult.Conflict(existing)
            } else {
                val updated = existing.copy(
                    deletedAt = deletedAt,
                    remoteUpdatedAt = nextTimestamp++,
                )
                trips[updated.id] = updated
                cascadeTripTombstone(updated.id, deletedAt)
                RemoteWriteResult.Applied(updated)
            }
        }

    override suspend fun pushCatch(entry: CatchEntry): AppResult<RemoteWriteResult<CatchEntry>> =
        push("catch:${entry.id}") {
            writeEntity(
                record = entry,
                existing = catches[entry.id],
                expected = entry.remoteUpdatedAt,
                sameContent = SyncSnapshotMerger::sameCatchContent,
                withRemoteTimestamp = { record, ts ->
                    record.copy(remoteUpdatedAt = ts, syncState = SyncState.CLEAN, lastSyncError = null)
                },
                store = { catches[it.id] = it },
            )
        }

    override suspend fun pushExpense(expense: Expense): AppResult<RemoteWriteResult<Expense>> =
        push("expense:${expense.id}") {
            writeEntity(
                record = expense,
                existing = expenses[expense.id],
                expected = expense.remoteUpdatedAt,
                sameContent = SyncSnapshotMerger::sameExpenseContent,
                withRemoteTimestamp = { record, ts ->
                    record.copy(remoteUpdatedAt = ts, syncState = SyncState.CLEAN, lastSyncError = null)
                },
                store = { expenses[it.id] = it },
            )
        }

    override suspend fun pushSale(sale: Sale): AppResult<RemoteWriteResult<Sale>> =
        push("sale:${sale.id}") {
            writeEntity(
                record = sale,
                existing = sales[sale.id],
                expected = sale.remoteUpdatedAt,
                sameContent = SyncSnapshotMerger::sameSaleContent,
                withRemoteTimestamp = { record, ts ->
                    record.copy(remoteUpdatedAt = ts, syncState = SyncState.CLEAN, lastSyncError = null)
                },
                store = { sales[it.id] = it },
            )
        }

    override suspend fun pullAll(): AppResult<RemoteSnapshot> {
        pullCount += 1
        pullFailure?.let { return AppResult.Failure(it) }
        snapshotOverride?.let { return AppResult.Success(it) }
        return AppResult.Success(
            RemoteSnapshot(
                profile = profiles.values.firstOrNull(),
                business = business,
                vessels = vessels.values.toList(),
                trips = trips.values.toList(),
                catches = catches.values.toList(),
                expenses = expenses.values.toList(),
                sales = sales.values.toList(),
            ),
        )
    }

    private suspend fun <T> push(
        key: String,
        block: suspend () -> RemoteWriteResult<T>,
    ): AppResult<RemoteWriteResult<T>> {
        pushLog += key
        beforePush?.invoke(key)
        failure?.invoke(key)?.let { return AppResult.Failure(it) }
        afterPush?.invoke(key)
        return AppResult.Success(block())
    }

    private fun <T> writeEntity(
        record: T,
        existing: T?,
        expected: Long?,
        sameContent: (T, T) -> Boolean,
        withRemoteTimestamp: (T, Long) -> T,
        store: (T) -> Unit,
    ): RemoteWriteResult<T> {
        if (existing == null) {
            if (expected != null) return RemoteWriteResult.Conflict(null)
            val applied = withRemoteTimestamp(record, nextTimestamp++)
            store(applied)
            return RemoteWriteResult.Applied(applied)
        }
        val existingTimestamp = when (existing) {
            is UserProfile -> existing.remoteUpdatedAt
            is Vessel -> existing.remoteUpdatedAt
            is CatchEntry -> existing.remoteUpdatedAt
            is Expense -> existing.remoteUpdatedAt
            is Sale -> existing.remoteUpdatedAt
            else -> null
        }
        if (expected == null || existingTimestamp != expected) {
            return if (sameContent(existing, record)) {
                RemoteWriteResult.Applied(existing)
            } else {
                RemoteWriteResult.Conflict(existing)
            }
        }
        if (sameContent(existing, record)) {
            return RemoteWriteResult.Applied(existing)
        }
        val applied = withRemoteTimestamp(record, nextTimestamp++)
        store(applied)
        return RemoteWriteResult.Applied(applied)
    }

    private fun cascadeTripTombstone(tripId: String, deletedAt: Long) {
        catches.replaceAll { _, entry ->
            if (entry.tripId == tripId && entry.deletedAt == null) {
                entry.copy(
                    deletedAt = deletedAt,
                    remoteUpdatedAt = nextTimestamp++,
                    syncState = SyncState.CLEAN,
                    lastSyncError = null,
                )
            } else {
                entry
            }
        }
        expenses.replaceAll { _, entry ->
            if (entry.tripId == tripId && entry.deletedAt == null) {
                entry.copy(
                    deletedAt = deletedAt,
                    remoteUpdatedAt = nextTimestamp++,
                    syncState = SyncState.CLEAN,
                    lastSyncError = null,
                )
            } else {
                entry
            }
        }
        sales.replaceAll { _, entry ->
            if (entry.tripId == tripId && entry.deletedAt == null) {
                entry.copy(
                    deletedAt = deletedAt,
                    remoteUpdatedAt = nextTimestamp++,
                    syncState = SyncState.CLEAN,
                    lastSyncError = null,
                )
            } else {
                entry
            }
        }
    }

    private fun sameTripBaseContent(a: Trip, b: Trip): Boolean =
        a.copy(
            status = TripStatus.DRAFT,
            submittedAt = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        ) == b.copy(
            status = TripStatus.DRAFT,
            submittedAt = null,
            localUpdatedAt = 0L,
            remoteUpdatedAt = null,
            syncState = SyncState.CLEAN,
            lastSyncError = null,
        )

    private fun sameTripMetadata(a: Trip, b: Trip): Boolean =
        a.vesselId == b.vesselId &&
            a.departureAt == b.departureAt &&
            a.returnAt == b.returnAt &&
            a.generalArea == b.generalArea &&
            a.notes == b.notes
}
