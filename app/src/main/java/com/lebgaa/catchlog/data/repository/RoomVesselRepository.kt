package com.lebgaa.catchlog.data.repository

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.common.TransactionRunner
import com.lebgaa.catchlog.domain.common.runRepositoryResult
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.validation.VesselValidationResult
import com.lebgaa.catchlog.domain.validation.VesselValidator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RoomVesselRepository(
    private val database: CatchLogDatabase,
    private val membershipProvider: MembershipProvider,
    private val transactionRunner: TransactionRunner,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : VesselRepository {
    private val vesselDao get() = database.vesselDao()
    private val tripDao get() = database.tripDao()

    override fun observeVessels(): Flow<List<Vessel>> =
        membershipProvider.observeMembership().flatMapLatest { membership ->
            if (membership == null) {
                flowOf(emptyList())
            } else {
                vesselDao.observeActive(membership.businessId).map { entities ->
                    entities.map(VesselEntity::toDomain)
                }
            }
        }

    override fun observeVessel(vesselId: String): Flow<Vessel?> =
        membershipProvider.observeMembership().flatMapLatest { membership ->
            if (membership == null) {
                flowOf(null)
            } else {
                vesselDao.observeActiveById(membership.businessId, vesselId).map { it?.toDomain() }
            }
        }

    override suspend fun createVessel(input: VesselInput): AppResult<Vessel> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.OWNER) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }
        val validation = VesselValidator.validate(input)
        if (validation is VesselValidationResult.Invalid) {
            return@runRepositoryResult AppResult.Failure(AppError.Validation(validation.errors))
        }
        val cleaned = (validation as VesselValidationResult.Valid).input

        transactionRunner.runInTransaction<AppResult<Vessel>> {
            if (vesselDao.findActiveByName(membership.businessId, cleaned.name) != null) {
                return@runInTransaction AppResult.Failure(
                    AppError.Validation(listOf(FieldError("name", ValidationCode.DUPLICATE_NAME))),
                )
            }
            val now = clock()
            val entity = VesselEntity(
                id = idGenerator(),
                businessId = membership.businessId,
                name = cleaned.name,
                registrationNumber = cleaned.registrationNumber,
                notes = cleaned.notes,
                createdAt = now,
                localUpdatedAt = now,
                remoteUpdatedAt = null,
                syncState = SyncState.PENDING,
                lastSyncError = null,
                deletedAt = null,
            )
            vesselDao.upsert(entity)
            AppResult.Success(entity.toDomain())
        }
    }

    override suspend fun updateVessel(
        vesselId: String,
        input: VesselInput,
    ): AppResult<Vessel> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.OWNER) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        transactionRunner.runInTransaction<AppResult<Vessel>> {
            val current = vesselDao.getById(vesselId)
            if (
                current == null ||
                current.businessId != membership.businessId ||
                current.deletedAt != null
            ) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }

            val validation = VesselValidator.validate(input)
            if (validation is VesselValidationResult.Invalid) {
                return@runInTransaction AppResult.Failure(AppError.Validation(validation.errors))
            }
            val cleaned = (validation as VesselValidationResult.Valid).input
            if (
                vesselDao.findOtherActiveByName(
                    businessId = membership.businessId,
                    vesselName = cleaned.name,
                    excludeVesselId = vesselId,
                ) != null
            ) {
                return@runInTransaction AppResult.Failure(
                    AppError.Validation(listOf(FieldError("name", ValidationCode.DUPLICATE_NAME))),
                )
            }

            val updated = current.copy(
                name = cleaned.name,
                registrationNumber = cleaned.registrationNumber,
                notes = cleaned.notes,
                localUpdatedAt = clock(),
                syncState = SyncState.PENDING,
                lastSyncError = null,
            )
            vesselDao.upsert(updated)
            AppResult.Success(updated.toDomain())
        }
    }

    override suspend fun deleteVessel(vesselId: String): AppResult<Unit> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.OWNER) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }

        transactionRunner.runInTransaction<AppResult<Unit>> {
            val current = vesselDao.getById(vesselId)
            if (
                current == null ||
                current.businessId != membership.businessId ||
                current.deletedAt != null
            ) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }
            if (tripDao.countActiveByVessel(vesselId) > 0) {
                return@runInTransaction AppResult.Failure(AppError.VesselInUse)
            }
            val now = clock()
            vesselDao.upsert(
                current.copy(
                    deletedAt = now,
                    localUpdatedAt = now,
                    syncState = SyncState.PENDING,
                    lastSyncError = null,
                ),
            )
            AppResult.Success(Unit)
        }
    }
}
