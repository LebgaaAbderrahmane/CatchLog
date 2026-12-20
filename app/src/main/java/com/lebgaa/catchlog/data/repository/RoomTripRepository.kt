package com.lebgaa.catchlog.data.repository

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.data.local.toEntity
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.common.TransactionRunner
import com.lebgaa.catchlog.domain.common.newTripReference
import com.lebgaa.catchlog.domain.common.runRepositoryResult
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.usecase.TripAccessRules
import com.lebgaa.catchlog.domain.validation.TripValidationResult
import com.lebgaa.catchlog.domain.validation.TripValidator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RoomTripRepository(
    private val database: CatchLogDatabase,
    private val membershipProvider: MembershipProvider,
    private val transactionRunner: TransactionRunner,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : TripRepository {
    private val tripDao get() = database.tripDao()
    private val vesselDao get() = database.vesselDao()
    private val profileDao get() = database.profileDao()
    private val catchEntryDao get() = database.catchEntryDao()
    private val expenseDao get() = database.expenseDao()
    private val saleDao get() = database.saleDao()

    override fun observeTrips(query: TripQuery): Flow<List<Trip>> =
        membershipProvider.observeMembership().flatMapLatest { membership ->
            if (membership == null) {
                flowOf(emptyList())
            } else {
                val tripsFlow = when (membership.role) {
                    UserRole.OWNER -> tripDao.observeForOwner(membership.businessId)
                    UserRole.CAPTAIN -> tripDao.observeForCaptain(membership.businessId, membership.userId)
                }
                combine(
                    tripsFlow,
                    vesselDao.observeActive(membership.businessId),
                ) { tripEntities, vessels ->
                    val vesselNames = vessels.associate { it.id to it.name }
                    filterAndSortTrips(
                        trips = tripEntities.map { it.toDomain() },
                        query = query,
                        vesselNames = vesselNames,
                    )
                }
            }
        }

    override fun observeTrip(tripId: String): Flow<Trip?> = combine(
        membershipProvider.observeMembership(),
        tripDao.observeActiveById(tripId),
    ) { membership, entity ->
        val trip = entity?.toDomain()
        if (membership != null && trip != null && TripAccessRules.isReadable(membership, trip)) {
            trip
        } else {
            null
        }
    }

    override suspend fun createTrip(input: TripInput): AppResult<Trip> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        val validation = TripValidator.validate(input)
        if (validation is TripValidationResult.Invalid) {
            return@runRepositoryResult AppResult.Failure(AppError.Validation(validation.errors))
        }
        val cleaned = (validation as TripValidationResult.Valid).input

        transactionRunner.runInTransaction<AppResult<Trip>> {
            if (!isVesselActiveInBusiness(cleaned.vesselId, membership.businessId)) {
                return@runInTransaction AppResult.Failure(
                    AppError.Validation(listOf(FieldError("vesselId", ValidationCode.INVALID_FORMAT))),
                )
            }
            val captainName = profileDao.getById(membership.userId)
                ?.fullName
                ?.trim()
                .orEmpty()
            if (captainName.isBlank()) {
                return@runInTransaction AppResult.Failure(AppError.AuthenticationRequired)
            }

            val now = clock()
            val tripId = idGenerator()
            val entity = TripEntity(
                id = tripId,
                businessId = membership.businessId,
                tripReference = newTripReference(cleaned.departureAt, tripId),
                vesselId = cleaned.vesselId,
                captainId = membership.userId,
                captainNameSnapshot = captainName,
                status = TripStatus.DRAFT,
                departureAt = cleaned.departureAt,
                returnAt = cleaned.returnAt,
                generalArea = cleaned.generalArea,
                notes = cleaned.notes,
                submittedAt = null,
                createdAt = now,
                localUpdatedAt = now,
                remoteUpdatedAt = null,
                syncState = SyncState.PENDING,
                lastSyncError = null,
                deletedAt = null,
            )
            tripDao.upsert(entity)
            AppResult.Success(entity.toDomain())
        }
    }

    override suspend fun updateTrip(
        tripId: String,
        input: TripInput,
    ): AppResult<Trip> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        transactionRunner.runInTransaction<AppResult<Trip>> {
            val current = tripDao.getById(tripId)?.toDomain()
            val accessError = TripAccessRules.mutationAccessError(
                membership = membership,
                trip = current,
                operation = TripOperation.EDIT_TRIP,
            )
            if (accessError != null) return@runInTransaction AppResult.Failure(accessError)
            val existing = current ?: return@runInTransaction AppResult.Failure(AppError.NotFound)

            val validation = TripValidator.validate(input)
            if (validation is TripValidationResult.Invalid) {
                return@runInTransaction AppResult.Failure(AppError.Validation(validation.errors))
            }
            val cleaned = (validation as TripValidationResult.Valid).input
            if (!isVesselActiveInBusiness(cleaned.vesselId, membership.businessId)) {
                return@runInTransaction AppResult.Failure(
                    AppError.Validation(listOf(FieldError("vesselId", ValidationCode.INVALID_FORMAT))),
                )
            }

            val updated = existing.copy(
                vesselId = cleaned.vesselId,
                departureAt = cleaned.departureAt,
                returnAt = cleaned.returnAt,
                generalArea = cleaned.generalArea,
                notes = cleaned.notes,
                localUpdatedAt = clock(),
                syncState = SyncState.PENDING,
                lastSyncError = null,
            )
            tripDao.upsert(updated.toEntity())
            AppResult.Success(updated)
        }
    }

    override suspend fun deleteDraftTrip(tripId: String): AppResult<Unit> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        transactionRunner.runInTransaction<AppResult<Unit>> {
            val current = tripDao.getById(tripId)?.toDomain()
            val accessError = TripAccessRules.mutationAccessError(
                membership = membership,
                trip = current,
                operation = TripOperation.DELETE_TRIP,
            )
            if (accessError != null) return@runInTransaction AppResult.Failure(accessError)
            val existing = current ?: return@runInTransaction AppResult.Failure(AppError.NotFound)

            val now = clock()
            tripDao.upsert(
                existing.copy(
                    deletedAt = now,
                    localUpdatedAt = now,
                    syncState = SyncState.PENDING,
                    lastSyncError = null,
                ).toEntity(),
            )
            catchEntryDao.getActiveByTrip(tripId).forEach { entry ->
                catchEntryDao.upsert(
                    entry.copy(
                        deletedAt = now,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ),
                )
            }
            expenseDao.getActiveByTrip(tripId).forEach { entry ->
                expenseDao.upsert(
                    entry.copy(
                        deletedAt = now,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ),
                )
            }
            saleDao.getActiveByTrip(tripId).forEach { entry ->
                saleDao.upsert(
                    entry.copy(
                        deletedAt = now,
                        localUpdatedAt = now,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    ),
                )
            }
            AppResult.Success(Unit)
        }
    }

    override suspend fun startTrip(tripId: String): AppResult<Trip> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        transactionRunner.runInTransaction<AppResult<Trip>> {
            val current = tripDao.getById(tripId)?.toDomain()
            val accessError = TripAccessRules.mutationAccessError(
                membership = membership,
                trip = current,
                operation = TripOperation.START_TRIP,
            )
            if (accessError != null) return@runInTransaction AppResult.Failure(accessError)
            val existing = current ?: return@runInTransaction AppResult.Failure(AppError.NotFound)

            val errors = TripValidator.validateStoredTrip(
                trip = existing,
                vesselIsActiveInBusiness = isVesselActiveInBusiness(
                    existing.vesselId,
                    membership.businessId,
                ),
            )
            if (errors.isNotEmpty()) {
                return@runInTransaction AppResult.Failure(AppError.Validation(errors))
            }

            val updated = existing.copy(
                status = TripStatus.ACTIVE,
                localUpdatedAt = clock(),
                syncState = SyncState.PENDING,
                lastSyncError = null,
            )
            tripDao.upsert(updated.toEntity())
            AppResult.Success(updated)
        }
    }

    override suspend fun submitTrip(tripId: String): AppResult<Trip> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        transactionRunner.runInTransaction<AppResult<Trip>> {
            val current = tripDao.getById(tripId)?.toDomain()
            if (current == null || !TripAccessRules.isCaptainWriter(membership, current)) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }
            if (current.status == TripStatus.SUBMITTED) {
                // Idempotent retry by the same assigned Captain; no new dirty transition.
                return@runInTransaction AppResult.Success(current)
            }

            val accessError = TripAccessRules.mutationAccessError(
                membership = membership,
                trip = current,
                operation = TripOperation.SUBMIT_TRIP,
            )
            if (accessError != null) return@runInTransaction AppResult.Failure(accessError)

            val storedErrors = TripValidator.validateStoredTrip(
                trip = current,
                vesselIsActiveInBusiness = isVesselActiveInBusiness(
                    current.vesselId,
                    membership.businessId,
                ),
            )
            if (storedErrors.isNotEmpty()) {
                return@runInTransaction AppResult.Failure(AppError.Validation(storedErrors))
            }
            val catches = catchEntryDao.getActiveByTrip(tripId)
            val sales = saleDao.getActiveByTrip(tripId)
            val submissionErrors = TripValidator.validateSubmissionEntries(
                catchCount = catches.size,
                saleCount = sales.size,
            )
            if (submissionErrors.isNotEmpty()) {
                return@runInTransaction AppResult.Failure(AppError.Validation(submissionErrors))
            }

            val now = clock()
            val updated = current.copy(
                status = TripStatus.SUBMITTED,
                submittedAt = now,
                localUpdatedAt = now,
                syncState = SyncState.PENDING,
                lastSyncError = null,
            )
            tripDao.upsert(updated.toEntity())
            AppResult.Success(updated)
        }
    }

    private suspend fun isVesselActiveInBusiness(
        vesselId: String,
        businessId: String,
    ): Boolean {
        val vessel = vesselDao.getById(vesselId) ?: return false
        return vessel.businessId == businessId && vessel.deletedAt == null
    }

    private fun filterAndSortTrips(
        trips: List<Trip>,
        query: TripQuery,
        vesselNames: Map<String, String>,
    ): List<Trip> {
        val search = query.search.trim()
        return trips
            .asSequence()
            .filter { query.status == null || it.status == query.status }
            .filter { query.departureFrom == null || it.departureAt >= query.departureFrom }
            .filter { query.departureTo == null || it.departureAt <= query.departureTo }
            .filter { query.vesselId == null || it.vesselId == query.vesselId }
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
                    TripSort.DEPARTURE_NEWEST ->
                        compareByDescending<Trip> { it.departureAt }.thenBy { it.id }

                    TripSort.DEPARTURE_OLDEST ->
                        compareBy<Trip> { it.departureAt }.thenBy { it.id }

                    TripSort.RECENTLY_UPDATED ->
                        compareByDescending<Trip> { it.localUpdatedAt }.thenBy { it.id }
                },
            )
            .toList()
    }
}
