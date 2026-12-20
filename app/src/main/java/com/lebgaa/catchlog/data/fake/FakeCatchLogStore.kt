package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

/**
 * Shared in-memory state for the deterministic fake repositories.
 * No Android, Room, network, or Supabase dependency is involved.
 */
class FakeCatchLogStore(
    private val clock: () -> Long = System::currentTimeMillis,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    initialSession: SessionState = SessionState.Unauthenticated,
    initialProfile: UserProfile? = null,
    initialBusiness: Business? = null,
    initialVessels: List<Vessel> = emptyList(),
    initialTrips: List<Trip> = emptyList(),
    initialCatches: List<CatchEntry> = emptyList(),
    initialExpenses: List<Expense> = emptyList(),
    initialSales: List<Sale> = emptyList(),
    initialSyncStatus: SyncStatus = SyncStatus(),
    var isOnline: Boolean = true,
) {
    val session = MutableStateFlow(initialSession)
    val profile = MutableStateFlow(initialProfile)
    val business = MutableStateFlow(initialBusiness)
    val vessels = MutableStateFlow(initialVessels)
    val trips = MutableStateFlow(initialTrips)
    val catches = MutableStateFlow(initialCatches)
    val expenses = MutableStateFlow(initialExpenses)
    val sales = MutableStateFlow(initialSales)
    val syncStatus = MutableStateFlow(initialSyncStatus)
    val revision = MutableStateFlow(0L)

    fun now(): Long = clock()

    fun newId(): String = idFactory()

    fun touch() {
        revision.value = revision.value + 1L
    }

    fun currentUserId(): String? = (session.value as? SessionState.Authenticated)?.userId

    fun currentEmail(): String? = (session.value as? SessionState.Authenticated)?.email

    fun currentRole(): UserRole? = profile.value?.role

    fun currentBusinessId(): String? = profile.value?.businessId

    fun isOwner(): Boolean = currentRole() == UserRole.OWNER

    fun isCaptain(): Boolean = currentRole() == UserRole.CAPTAIN

    fun pendingCount(): Int {
        val profilePending = listOfNotNull(profile.value).count { it.syncState != SyncState.CLEAN }
        val businessPending = listOfNotNull(business.value).count { it.syncState != SyncState.CLEAN }
        val vesselPending = vessels.value.count { it.syncState != SyncState.CLEAN }
        val tripPending = trips.value.count { it.syncState != SyncState.CLEAN }
        val catchPending = catches.value.count { it.syncState != SyncState.CLEAN }
        val expensePending = expenses.value.count { it.syncState != SyncState.CLEAN }
        val salePending = sales.value.count { it.syncState != SyncState.CLEAN }
        return profilePending + businessPending + vesselPending + tripPending +
            catchPending + expensePending + salePending
    }

    fun conflictTripIds(): Set<String> {
        val tripIds = trips.value.filter { it.syncState == SyncState.CONFLICT }.map { it.id }.toMutableSet()
        tripIds += catches.value.filter { it.syncState == SyncState.CONFLICT }.map { it.tripId }
        tripIds += expenses.value.filter { it.syncState == SyncState.CONFLICT }.map { it.tripId }
        tripIds += sales.value.filter { it.syncState == SyncState.CONFLICT }.map { it.tripId }
        return tripIds
    }

    fun updateSyncStatus(
        transform: (SyncStatus) -> SyncStatus,
    ) {
        syncStatus.value = transform(syncStatus.value).copy(
            pendingCount = pendingCount(),
            conflictTripIds = conflictTripIds(),
        )
    }

    fun clearLocalData() {
        profile.value = null
        business.value = null
        vessels.value = emptyList()
        trips.value = emptyList()
        catches.value = emptyList()
        expenses.value = emptyList()
        sales.value = emptyList()
        syncStatus.value = SyncStatus()
        touch()
    }

    fun activeTripsForVessel(vesselId: String): List<Trip> =
        trips.value.filter { it.vesselId == vesselId && it.deletedAt == null }

    fun accessibleTrip(tripId: String): Trip? {
        val trip = trips.value.firstOrNull { it.id == tripId && it.deletedAt == null } ?: return null
        if (trip.businessId != currentBusinessId()) return null
        return when (currentRole()) {
            UserRole.OWNER -> trip
            UserRole.CAPTAIN -> trip.takeIf { it.captainId == currentUserId() }
            null -> null
        }
    }

    fun canEditTrip(trip: Trip): Boolean =
        currentRole() == UserRole.CAPTAIN &&
            trip.captainId == currentUserId() &&
            trip.businessId == currentBusinessId() &&
            trip.deletedAt == null

    fun activeEntriesForTrip(tripId: String) = Triple(
        catches.value.filter { it.tripId == tripId && it.deletedAt == null },
        expenses.value.filter { it.tripId == tripId && it.deletedAt == null },
        sales.value.filter { it.tripId == tripId && it.deletedAt == null },
    )

    fun countPending(): Int = pendingCount()

    fun markSynced() {
        profile.value = profile.value?.copy(syncState = SyncState.CLEAN, lastSyncError = null)
        business.value = business.value?.copy(syncState = SyncState.CLEAN, lastSyncError = null)
        vessels.value = vessels.value.map {
            if (it.syncState == SyncState.CLEAN || it.syncState == SyncState.CONFLICT) it else it.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = it.remoteUpdatedAt ?: now(),
            )
        }
        trips.value = trips.value.map {
            if (it.syncState == SyncState.CLEAN || it.syncState == SyncState.CONFLICT) it else it.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = it.remoteUpdatedAt ?: now(),
            )
        }
        catches.value = catches.value.map {
            if (it.syncState == SyncState.CLEAN || it.syncState == SyncState.CONFLICT) it else it.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = it.remoteUpdatedAt ?: now(),
            )
        }
        expenses.value = expenses.value.map {
            if (it.syncState == SyncState.CLEAN || it.syncState == SyncState.CONFLICT) it else it.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = it.remoteUpdatedAt ?: now(),
            )
        }
        sales.value = sales.value.map {
            if (it.syncState == SyncState.CLEAN || it.syncState == SyncState.CONFLICT) it else it.copy(
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                remoteUpdatedAt = it.remoteUpdatedAt ?: now(),
            )
        }
    }
}

internal fun Trip.isEditableStatus(): Boolean =
    status == TripStatus.DRAFT || status == TripStatus.ACTIVE
