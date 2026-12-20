package com.lebgaa.catchlog.data.repository

import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.common.TransactionRunner
import com.lebgaa.catchlog.domain.common.runRepositoryResult
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.usecase.TripAccessRules
import com.lebgaa.catchlog.domain.validation.CatchValidationResult
import com.lebgaa.catchlog.domain.validation.EntryValidator
import com.lebgaa.catchlog.domain.validation.ExpenseValidationResult
import com.lebgaa.catchlog.domain.validation.SaleValidationResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RoomTripEntryRepository(
    private val database: CatchLogDatabase,
    private val membershipProvider: MembershipProvider,
    private val transactionRunner: TransactionRunner,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) : TripEntryRepository {
    private val tripDao get() = database.tripDao()
    private val catchEntryDao get() = database.catchEntryDao()
    private val expenseDao get() = database.expenseDao()
    private val saleDao get() = database.saleDao()

    override fun observeEntries(tripId: String): Flow<TripEntries> =
        membershipProvider.observeMembership().flatMapLatest { membership ->
            if (membership == null) {
                flowOf(TripEntries())
            } else {
                combine(
                    tripDao.observeActiveById(tripId),
                    catchEntryDao.observeActiveByTrip(tripId),
                    expenseDao.observeActiveByTrip(tripId),
                    saleDao.observeActiveByTrip(tripId),
                ) { tripEntity, catches, expenses, sales ->
                    val trip = tripEntity?.toDomain()
                    if (trip == null || !TripAccessRules.isReadable(membership, trip)) {
                        TripEntries()
                    } else {
                        TripEntries(
                            catches = catches.map { it.toDomain() },
                            expenses = expenses.map { it.toDomain() },
                            sales = sales.map { it.toDomain() },
                        )
                    }
                }
            }
        }

    override suspend fun addCatch(tripId: String, input: CatchInput): AppResult<CatchEntry> =
        runRepositoryResult {
            val membership = membershipProvider.currentMembership()
                ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
            if (membership.role != UserRole.CAPTAIN) {
                return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
            }
            val captain = membership

            transactionRunner.runInTransaction {
                when (
                    val access = authorizeTrip(captain, tripId, TripOperation.ADD_CATCH)
                ) {
                    is TripAccess.Denied -> return@runInTransaction AppResult.Failure(access.error)
                    is TripAccess.Allowed -> {
                        val validation = EntryValidator.validateCatch(input)
                        if (validation is CatchValidationResult.Invalid) {
                            return@runInTransaction AppResult.Failure(
                                AppError.Validation(validation.errors),
                            )
                        }
                        val cleaned = (validation as CatchValidationResult.Valid).input
                        val now = clock()
                        val entity = CatchEntryEntity(
                            id = idGenerator(),
                            businessId = access.trip.businessId,
                            tripId = access.trip.id,
                            species = cleaned.species,
                            weightGrams = cleaned.weightGrams,
                            qualityGrade = cleaned.qualityGrade,
                            notes = cleaned.notes,
                            createdAt = now,
                            localUpdatedAt = now,
                            remoteUpdatedAt = null,
                            syncState = SyncState.PENDING,
                            lastSyncError = null,
                            deletedAt = null,
                        )
                        catchEntryDao.upsert(entity)
                        AppResult.Success(entity.toDomain())
                    }
                }
            }
        }

    override suspend fun updateCatch(entryId: String, input: CatchInput): AppResult<CatchEntry> =
        runRepositoryResult {
            val membership = membershipProvider.currentMembership()
                ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
            if (membership.role != UserRole.CAPTAIN) {
                return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
            }
            val captain = membership

            transactionRunner.runInTransaction {
                val existing = catchEntryDao.getById(entryId)
                if (existing == null || existing.deletedAt != null) {
                    return@runInTransaction AppResult.Failure(AppError.NotFound)
                }
                when (
                    val access = authorizeParent(
                        captain = captain,
                        entryBusinessId = existing.businessId,
                        tripId = existing.tripId,
                        operation = TripOperation.EDIT_CATCH,
                    )
                ) {
                    is TripAccess.Denied -> return@runInTransaction AppResult.Failure(access.error)
                    is TripAccess.Allowed -> {
                        val validation = EntryValidator.validateCatch(input)
                        if (validation is CatchValidationResult.Invalid) {
                            return@runInTransaction AppResult.Failure(
                                AppError.Validation(validation.errors),
                            )
                        }
                        val cleaned = (validation as CatchValidationResult.Valid).input
                        val updated = existing.copy(
                            species = cleaned.species,
                            weightGrams = cleaned.weightGrams,
                            qualityGrade = cleaned.qualityGrade,
                            notes = cleaned.notes,
                            localUpdatedAt = clock(),
                            syncState = SyncState.PENDING,
                            lastSyncError = null,
                        )
                        catchEntryDao.upsert(updated)
                        AppResult.Success(updated.toDomain())
                    }
                }
            }
        }

    override suspend fun deleteCatch(entryId: String): AppResult<Unit> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }
        val captain = membership

        transactionRunner.runInTransaction {
            val existing = catchEntryDao.getById(entryId)
            if (existing == null || existing.deletedAt != null) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }
            when (
                val access = authorizeParent(
                    captain = captain,
                    entryBusinessId = existing.businessId,
                    tripId = existing.tripId,
                    operation = TripOperation.DELETE_CATCH,
                )
            ) {
                is TripAccess.Denied -> AppResult.Failure(access.error)
                is TripAccess.Allowed -> {
                    val now = clock()
                    catchEntryDao.upsert(
                        existing.copy(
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
    }

    override suspend fun addExpense(
        tripId: String,
        input: ExpenseInput,
    ): AppResult<Expense> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }
        val captain = membership

        transactionRunner.runInTransaction {
            when (
                val access = authorizeTrip(captain, tripId, TripOperation.ADD_EXPENSE)
            ) {
                is TripAccess.Denied -> return@runInTransaction AppResult.Failure(access.error)
                is TripAccess.Allowed -> {
                    val validation = EntryValidator.validateExpense(input)
                    if (validation is ExpenseValidationResult.Invalid) {
                        return@runInTransaction AppResult.Failure(
                            AppError.Validation(validation.errors),
                        )
                    }
                    val cleaned = (validation as ExpenseValidationResult.Valid).input
                    val now = clock()
                    val entity = ExpenseEntity(
                        id = idGenerator(),
                        businessId = access.trip.businessId,
                        tripId = access.trip.id,
                        category = cleaned.category,
                        amountMinor = cleaned.amountMinor,
                        note = cleaned.note,
                        incurredAt = cleaned.incurredAt,
                        createdAt = now,
                        localUpdatedAt = now,
                        remoteUpdatedAt = null,
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                        deletedAt = null,
                    )
                    expenseDao.upsert(entity)
                    AppResult.Success(entity.toDomain())
                }
            }
        }
    }

    override suspend fun updateExpense(
        entryId: String,
        input: ExpenseInput,
    ): AppResult<Expense> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }
        val captain = membership

        transactionRunner.runInTransaction {
            val existing = expenseDao.getById(entryId)
            if (existing == null || existing.deletedAt != null) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }
            when (
                val access = authorizeParent(
                    captain = captain,
                    entryBusinessId = existing.businessId,
                    tripId = existing.tripId,
                    operation = TripOperation.EDIT_EXPENSE,
                )
            ) {
                is TripAccess.Denied -> return@runInTransaction AppResult.Failure(access.error)
                is TripAccess.Allowed -> {
                    val validation = EntryValidator.validateExpense(input)
                    if (validation is ExpenseValidationResult.Invalid) {
                        return@runInTransaction AppResult.Failure(
                            AppError.Validation(validation.errors),
                        )
                    }
                    val cleaned = (validation as ExpenseValidationResult.Valid).input
                    val updated = existing.copy(
                        category = cleaned.category,
                        amountMinor = cleaned.amountMinor,
                        note = cleaned.note,
                        incurredAt = cleaned.incurredAt,
                        localUpdatedAt = clock(),
                        syncState = SyncState.PENDING,
                        lastSyncError = null,
                    )
                    expenseDao.upsert(updated)
                    AppResult.Success(updated.toDomain())
                }
            }
        }
    }

    override suspend fun deleteExpense(entryId: String): AppResult<Unit> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }
        val captain = membership

        transactionRunner.runInTransaction {
            val existing = expenseDao.getById(entryId)
            if (existing == null || existing.deletedAt != null) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }
            when (
                val access = authorizeParent(
                    captain = captain,
                    entryBusinessId = existing.businessId,
                    tripId = existing.tripId,
                    operation = TripOperation.DELETE_EXPENSE,
                )
            ) {
                is TripAccess.Denied -> AppResult.Failure(access.error)
                is TripAccess.Allowed -> {
                    val now = clock()
                    expenseDao.upsert(
                        existing.copy(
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
    }

    override suspend fun addSale(tripId: String, input: SaleInput): AppResult<Sale> =
        runRepositoryResult {
            val membership = membershipProvider.currentMembership()
                ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
            if (membership.role != UserRole.CAPTAIN) {
                return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
            }
            val captain = membership

            transactionRunner.runInTransaction {
                when (
                    val access = authorizeTrip(captain, tripId, TripOperation.ADD_SALE)
                ) {
                    is TripAccess.Denied -> return@runInTransaction AppResult.Failure(access.error)
                    is TripAccess.Allowed -> {
                        val validation = EntryValidator.validateSale(input)
                        if (validation is SaleValidationResult.Invalid) {
                            return@runInTransaction AppResult.Failure(
                                AppError.Validation(validation.errors),
                            )
                        }
                        val cleaned = (validation as SaleValidationResult.Valid).input
                        val now = clock()
                        val entity = SaleEntity(
                            id = idGenerator(),
                            businessId = access.trip.businessId,
                            tripId = access.trip.id,
                            species = cleaned.species,
                            weightGrams = cleaned.weightGrams,
                            buyerName = cleaned.buyerName,
                            totalAmountMinor = cleaned.totalAmountMinor,
                            soldAt = cleaned.soldAt,
                            createdAt = now,
                            localUpdatedAt = now,
                            remoteUpdatedAt = null,
                            syncState = SyncState.PENDING,
                            lastSyncError = null,
                            deletedAt = null,
                        )
                        saleDao.upsert(entity)
                        AppResult.Success(entity.toDomain())
                    }
                }
            }
        }

    override suspend fun updateSale(entryId: String, input: SaleInput): AppResult<Sale> =
        runRepositoryResult {
            val membership = membershipProvider.currentMembership()
                ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
            if (membership.role != UserRole.CAPTAIN) {
                return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
            }
            val captain = membership

            transactionRunner.runInTransaction {
                val existing = saleDao.getById(entryId)
                if (existing == null || existing.deletedAt != null) {
                    return@runInTransaction AppResult.Failure(AppError.NotFound)
                }
                when (
                    val access = authorizeParent(
                        captain = captain,
                        entryBusinessId = existing.businessId,
                        tripId = existing.tripId,
                        operation = TripOperation.EDIT_SALE,
                    )
                ) {
                    is TripAccess.Denied -> return@runInTransaction AppResult.Failure(access.error)
                    is TripAccess.Allowed -> {
                        val validation = EntryValidator.validateSale(input)
                        if (validation is SaleValidationResult.Invalid) {
                            return@runInTransaction AppResult.Failure(
                                AppError.Validation(validation.errors),
                            )
                        }
                        val cleaned = (validation as SaleValidationResult.Valid).input
                        val updated = existing.copy(
                            species = cleaned.species,
                            weightGrams = cleaned.weightGrams,
                            buyerName = cleaned.buyerName,
                            totalAmountMinor = cleaned.totalAmountMinor,
                            soldAt = cleaned.soldAt,
                            localUpdatedAt = clock(),
                            syncState = SyncState.PENDING,
                            lastSyncError = null,
                        )
                        saleDao.upsert(updated)
                        AppResult.Success(updated.toDomain())
                    }
                }
            }
        }

    override suspend fun deleteSale(entryId: String): AppResult<Unit> = runRepositoryResult {
        val membership = membershipProvider.currentMembership()
            ?: return@runRepositoryResult AppResult.Failure(AppError.AuthenticationRequired)
        if (membership.role != UserRole.CAPTAIN) {
            return@runRepositoryResult AppResult.Failure(AppError.PermissionDenied)
        }
        val captain = membership

        transactionRunner.runInTransaction {
            val existing = saleDao.getById(entryId)
            if (existing == null || existing.deletedAt != null) {
                return@runInTransaction AppResult.Failure(AppError.NotFound)
            }
            when (
                val access = authorizeParent(
                    captain = captain,
                    entryBusinessId = existing.businessId,
                    tripId = existing.tripId,
                    operation = TripOperation.DELETE_SALE,
                )
            ) {
                is TripAccess.Denied -> AppResult.Failure(access.error)
                is TripAccess.Allowed -> {
                    val now = clock()
                    saleDao.upsert(
                        existing.copy(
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
    }

    private suspend fun authorizeTrip(
        membership: ActiveMembership,
        tripId: String,
        operation: TripOperation,
    ): TripAccess {
        val trip = tripDao.getById(tripId)?.toDomain()
        val accessError = TripAccessRules.mutationAccessError(membership, trip, operation)
        return if (accessError != null || trip == null) {
            TripAccess.Denied(accessError ?: AppError.NotFound)
        } else {
            TripAccess.Allowed(trip)
        }
    }

    private suspend fun authorizeParent(
        captain: ActiveMembership,
        entryBusinessId: String,
        tripId: String,
        operation: TripOperation,
    ): TripAccess {
        val trip = tripDao.getById(tripId)?.toDomain()
        val accessError = TripAccessRules.mutationAccessError(captain, trip, operation)
        if (accessError != null) return TripAccess.Denied(accessError)
        if (
            trip == null ||
            entryBusinessId != captain.businessId ||
            entryBusinessId != trip.businessId
        ) {
            return TripAccess.Denied(AppError.NotFound)
        }
        return TripAccess.Allowed(trip)
    }

    private sealed interface TripAccess {
        data class Allowed(val trip: Trip) : TripAccess
        data class Denied(val error: AppError) : TripAccess
    }
}
