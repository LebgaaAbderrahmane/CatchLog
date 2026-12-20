package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.common.newTripReference
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FakeVesselRepository(
    private val store: FakeCatchLogStore,
) : VesselRepository {

    override fun observeVessels(): Flow<List<Vessel>> = store.revision.map {
        val businessId = store.currentBusinessId()
        if (businessId == null) {
            emptyList()
        } else {
            store.vessels.value
                .filter { it.businessId == businessId && it.deletedAt == null }
                .sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
        }
    }

    override fun observeVessel(vesselId: String): Flow<Vessel?> = store.revision.map {
        val businessId = store.currentBusinessId() ?: return@map null
        store.vessels.value.firstOrNull {
            it.id == vesselId && it.businessId == businessId && it.deletedAt == null
        }
    }

    override suspend fun createVessel(input: VesselInput): AppResult<Vessel> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isOwner()) return failure(AppError.PermissionDenied)
        val businessId = store.currentBusinessId() ?: return failure(AppError.PermissionDenied)
        validateVesselInput(input, businessId, excludingId = null).let { errors ->
            if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        }
        val now = store.now()
        val vessel = Vessel(
            id = store.newId(),
            businessId = businessId,
            name = normalizeRequired(input.name),
            registrationNumber = normalizeOptional(input.registrationNumber),
            notes = normalizeOptional(input.notes),
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = null,
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
            deletedAt = null,
        )
        store.vessels.value = store.vessels.value + vessel
        store.touch()
        return AppResult.Success(vessel)
    }

    override suspend fun updateVessel(vesselId: String, input: VesselInput): AppResult<Vessel> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isOwner()) return failure(AppError.PermissionDenied)
        val businessId = store.currentBusinessId() ?: return failure(AppError.PermissionDenied)
        val current = store.vessels.value.firstOrNull {
            it.id == vesselId && it.businessId == businessId && it.deletedAt == null
        } ?: return failure(AppError.NotFound)
        validateVesselInput(input, businessId, excludingId = vesselId).let { errors ->
            if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        }
        val updated = current.copy(
            name = normalizeRequired(input.name),
            registrationNumber = normalizeOptional(input.registrationNumber),
            notes = normalizeOptional(input.notes),
            localUpdatedAt = store.now(),
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
        )
        store.vessels.value = store.vessels.value.map { if (it.id == vesselId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun deleteVessel(vesselId: String): AppResult<Unit> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isOwner()) return failure(AppError.PermissionDenied)
        val businessId = store.currentBusinessId() ?: return failure(AppError.PermissionDenied)
        val current = store.vessels.value.firstOrNull {
            it.id == vesselId && it.businessId == businessId && it.deletedAt == null
        } ?: return failure(AppError.NotFound)
        if (store.activeTripsForVessel(vesselId).isNotEmpty()) {
            return failure(AppError.VesselInUse)
        }
        val now = store.now()
        val deleted = current.copy(
            deletedAt = now,
            localUpdatedAt = now,
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
        )
        store.vessels.value = store.vessels.value.map { if (it.id == vesselId) deleted else it }
        store.touch()
        return AppResult.Success(Unit)
    }

    private fun validateVesselInput(
        input: VesselInput,
        businessId: String,
        excludingId: String?,
    ): List<Pair<String, ValidationCode>> {
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        val name = normalizeRequired(input.name)
        if (name.isEmpty()) errors += "name" to ValidationCode.REQUIRED
        if (name.length > 80) errors += "name" to ValidationCode.TOO_LONG
        val registration = normalizeOptional(input.registrationNumber)
        if (registration != null && registration.length > 40) errors += "registrationNumber" to ValidationCode.TOO_LONG
        val notes = normalizeOptional(input.notes)
        if (notes != null && notes.length > 500) errors += "notes" to ValidationCode.TOO_LONG
        if (name.isNotEmpty() && store.vessels.value.any {
                it.businessId == businessId &&
                    it.deletedAt == null &&
                    it.id != excludingId &&
                    it.name.equals(name, ignoreCase = true)
            }
        ) {
            errors += "name" to ValidationCode.DUPLICATE_NAME
        }
        return errors
    }
}

class FakeTripRepository(
    private val store: FakeCatchLogStore,
) : TripRepository {

    override fun observeTrips(query: TripQuery): Flow<List<Trip>> = store.revision.map {
        val userRole = store.currentRole()
        val businessId = store.currentBusinessId()
        val userId = store.currentUserId()
        if (businessId == null || userRole == null || userId == null) {
            emptyList()
        } else {
            val search = query.search.trim()
            val vesselNames = store.vessels.value.associate { it.id to it.name }
            store.trips.value
                .filter { trip ->
                    trip.businessId == businessId &&
                        trip.deletedAt == null &&
                        when (userRole) {
                            UserRole.OWNER -> true
                            UserRole.CAPTAIN -> trip.captainId == userId
                        }
                }
                .filter { trip ->
                    query.status == null || trip.status == query.status
                }
                .filter { trip ->
                    query.departureFrom == null || trip.departureAt >= query.departureFrom
                }
                .filter { trip ->
                    query.departureTo == null || trip.departureAt <= query.departureTo
                }
                .filter { trip ->
                    query.vesselId == null || trip.vesselId == query.vesselId
                }
                .filter { trip ->
                    if (search.isEmpty()) {
                        true
                    } else {
                        trip.tripReference.contains(search, ignoreCase = true) ||
                            trip.generalArea?.contains(search, ignoreCase = true) == true ||
                            trip.notes?.contains(search, ignoreCase = true) == true ||
                            vesselNames[trip.vesselId]?.contains(search, ignoreCase = true) == true
                    }
                }
                .sortedWith(
                    when (query.sort) {
                        TripSort.DEPARTURE_NEWEST -> compareByDescending<Trip> { it.departureAt }.thenBy { it.id }
                        TripSort.DEPARTURE_OLDEST -> compareBy<Trip> { it.departureAt }.thenBy { it.id }
                        TripSort.RECENTLY_UPDATED -> compareByDescending<Trip> { it.localUpdatedAt }.thenBy { it.id }
                    },
                )
        }
    }

    override fun observeTrip(tripId: String): Flow<Trip?> = store.revision.map {
        store.accessibleTrip(tripId)
    }

    override suspend fun createTrip(input: TripInput): AppResult<Trip> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (!store.isCaptain()) return failure(AppError.PermissionDenied)
        val businessId = store.currentBusinessId() ?: return failure(AppError.PermissionDenied)
        val captainId = store.currentUserId() ?: return failure(AppError.AuthenticationRequired)
        val errors = validateTripInput(input, businessId)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val now = store.now()
        val id = store.newId()
        val trip = Trip(
            id = id,
            businessId = businessId,
            tripReference = newTripReference(input.departureAt, id),
            vesselId = input.vesselId,
            captainId = captainId,
            captainNameSnapshot = store.profile.value?.fullName?.trim().orEmpty().ifBlank { "Captain" },
            status = TripStatus.DRAFT,
            departureAt = input.departureAt,
            returnAt = input.returnAt,
            generalArea = normalizeOptional(input.generalArea),
            notes = normalizeOptional(input.notes),
            submittedAt = null,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = null,
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
            deletedAt = null,
        )
        store.trips.value = store.trips.value + trip
        store.touch()
        return AppResult.Success(trip)
    }

    override suspend fun updateTrip(tripId: String, input: TripInput): AppResult<Trip> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (store.currentRole() == UserRole.OWNER) return failure(AppError.PermissionDenied)
        if (!store.isCaptain()) return failure(AppError.PermissionDenied)
        val businessId = store.currentBusinessId() ?: return failure(AppError.PermissionDenied)
        val current = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (current.status == TripStatus.SUBMITTED) {
            return failure(AppError.InvalidTripState(current.status, TripOperation.EDIT_TRIP))
        }
        val errors = validateTripInput(input, businessId)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val updated = current.copy(
            vesselId = input.vesselId,
            departureAt = input.departureAt,
            returnAt = input.returnAt,
            generalArea = normalizeOptional(input.generalArea),
            notes = normalizeOptional(input.notes),
            localUpdatedAt = store.now(),
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
        )
        store.trips.value = store.trips.value.map { if (it.id == tripId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun deleteDraftTrip(tripId: String): AppResult<Unit> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (store.currentRole() == UserRole.OWNER) return failure(AppError.PermissionDenied)
        if (!store.isCaptain()) return failure(AppError.PermissionDenied)
        val current = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (current.status != TripStatus.DRAFT) {
            return failure(AppError.InvalidTripState(current.status, TripOperation.DELETE_TRIP))
        }
        val now = store.now()
        val pending = com.lebgaa.catchlog.domain.model.SyncState.PENDING
        store.trips.value = store.trips.value.map {
            if (it.id == tripId) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = pending,
                lastSyncError = null,
            ) else it
        }
        store.catches.value = store.catches.value.map {
            if (it.tripId == tripId && it.deletedAt == null) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = pending,
                lastSyncError = null,
            ) else it
        }
        store.expenses.value = store.expenses.value.map {
            if (it.tripId == tripId && it.deletedAt == null) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = pending,
                lastSyncError = null,
            ) else it
        }
        store.sales.value = store.sales.value.map {
            if (it.tripId == tripId && it.deletedAt == null) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = pending,
                lastSyncError = null,
            ) else it
        }
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun startTrip(tripId: String): AppResult<Trip> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (store.currentRole() == UserRole.OWNER) return failure(AppError.PermissionDenied)
        if (!store.isCaptain()) return failure(AppError.PermissionDenied)
        val current = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (current.status != TripStatus.DRAFT) {
            return failure(AppError.InvalidTripState(current.status, TripOperation.START_TRIP))
        }
        val errors = validateTripRecord(current)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val updated = current.copy(
            status = TripStatus.ACTIVE,
            localUpdatedAt = store.now(),
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
        )
        store.trips.value = store.trips.value.map { if (it.id == tripId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun submitTrip(tripId: String): AppResult<Trip> {
        if (store.currentUserId() == null) return failure(AppError.AuthenticationRequired)
        if (store.currentRole() == UserRole.OWNER) return failure(AppError.PermissionDenied)
        if (!store.isCaptain()) return failure(AppError.PermissionDenied)
        val current = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (current.status == TripStatus.SUBMITTED) return AppResult.Success(current)
        if (current.status != TripStatus.ACTIVE) {
            return failure(AppError.InvalidTripState(current.status, TripOperation.SUBMIT_TRIP))
        }
        val (catches, _, sales) = store.activeEntriesForTrip(tripId)
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        if (catches.isEmpty()) errors += "catches" to ValidationCode.REQUIRED
        if (sales.isEmpty()) errors += "sales" to ValidationCode.REQUIRED
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val updated = current.copy(
            status = TripStatus.SUBMITTED,
            submittedAt = store.now(),
            localUpdatedAt = store.now(),
            syncState = com.lebgaa.catchlog.domain.model.SyncState.PENDING,
            lastSyncError = null,
        )
        store.trips.value = store.trips.value.map { if (it.id == tripId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    private fun validateTripInput(input: TripInput, businessId: String): List<Pair<String, ValidationCode>> {
        val errors = validateTripRecord(
            vesselId = input.vesselId,
            departureAt = input.departureAt,
            returnAt = input.returnAt,
            generalArea = input.generalArea,
            notes = input.notes,
            businessId = businessId,
        )
        return errors
    }

    private fun validateTripRecord(trip: Trip): List<Pair<String, ValidationCode>> = validateTripRecord(
        vesselId = trip.vesselId,
        departureAt = trip.departureAt,
        returnAt = trip.returnAt,
        generalArea = trip.generalArea,
        notes = trip.notes,
        businessId = trip.businessId,
    )

    private fun validateTripRecord(
        vesselId: String,
        departureAt: Long,
        returnAt: Long?,
        generalArea: String?,
        notes: String?,
        businessId: String,
    ): List<Pair<String, ValidationCode>> {
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        val vessel = store.vessels.value.firstOrNull {
            it.id == vesselId && it.businessId == businessId && it.deletedAt == null
        }
        if (vessel == null) errors += "vesselId" to ValidationCode.INVALID_FORMAT
        if (departureAt <= 0L) errors += "departureAt" to ValidationCode.OUT_OF_RANGE
        if (returnAt != null && departureAt > 0L && returnAt < departureAt) {
            errors += "returnAt" to ValidationCode.INVALID_DATE_RANGE
        }
        val area = normalizeOptional(generalArea)
        if (area != null && area.length > 120) errors += "generalArea" to ValidationCode.TOO_LONG
        val cleanedNotes = normalizeOptional(notes)
        if (cleanedNotes != null && cleanedNotes.length > 1000) errors += "notes" to ValidationCode.TOO_LONG
        return errors
    }
}
