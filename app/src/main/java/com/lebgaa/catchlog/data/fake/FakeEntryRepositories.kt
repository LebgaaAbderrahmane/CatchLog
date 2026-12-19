package com.lebgaa.catchlog.data.fake

import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FakeTripEntryRepository(
    private val store: FakeCatchLogStore,
) : TripEntryRepository {

    override fun observeEntries(tripId: String): Flow<TripEntries> = store.revision.map {
        if (store.accessibleTrip(tripId) == null) {
            TripEntries()
        } else {
            TripEntries(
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
        }
    }

    override suspend fun addCatch(tripId: String, input: CatchInput): AppResult<CatchEntry> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val trip = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.ADD_CATCH))
        }
        val errors = validateCatch(input)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val now = store.now()
        val entry = CatchEntry(
            id = store.newId(),
            businessId = trip.businessId,
            tripId = trip.id,
            species = normalizeRequired(input.species),
            weightGrams = input.weightGrams,
            qualityGrade = normalizeOptional(input.qualityGrade),
            notes = normalizeOptional(input.notes),
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = null,
            syncState = SyncState.PENDING,
            lastSyncError = null,
            deletedAt = null,
        )
        store.catches.value = store.catches.value + entry
        store.touch()
        return AppResult.Success(entry)
    }

    override suspend fun updateCatch(entryId: String, input: CatchInput): AppResult<CatchEntry> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val current = store.catches.value.firstOrNull { it.id == entryId && it.deletedAt == null }
            ?: return failure(AppError.NotFound)
        val trip = store.accessibleTrip(current.tripId) ?: return failure(AppError.NotFound)
        if (current.businessId != trip.businessId) return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.EDIT_CATCH))
        }
        val errors = validateCatch(input)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val updated = current.copy(
            species = normalizeRequired(input.species),
            weightGrams = input.weightGrams,
            qualityGrade = normalizeOptional(input.qualityGrade),
            notes = normalizeOptional(input.notes),
            localUpdatedAt = store.now(),
            syncState = SyncState.PENDING,
            lastSyncError = null,
        )
        store.catches.value = store.catches.value.map { if (it.id == entryId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun deleteCatch(entryId: String): AppResult<Unit> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val current = store.catches.value.firstOrNull { it.id == entryId && it.deletedAt == null }
            ?: return failure(AppError.NotFound)
        val trip = store.accessibleTrip(current.tripId) ?: return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.DELETE_CATCH))
        }
        val now = store.now()
        store.catches.value = store.catches.value.map {
            if (it.id == entryId) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = SyncState.PENDING,
                lastSyncError = null,
            ) else it
        }
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun addExpense(tripId: String, input: ExpenseInput): AppResult<Expense> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val trip = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.ADD_EXPENSE))
        }
        val errors = validateExpense(input)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val now = store.now()
        val entry = Expense(
            id = store.newId(),
            businessId = trip.businessId,
            tripId = trip.id,
            category = input.category,
            amountMinor = input.amountMinor,
            note = normalizeOptional(input.note),
            incurredAt = input.incurredAt,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = null,
            syncState = SyncState.PENDING,
            lastSyncError = null,
            deletedAt = null,
        )
        store.expenses.value = store.expenses.value + entry
        store.touch()
        return AppResult.Success(entry)
    }

    override suspend fun updateExpense(entryId: String, input: ExpenseInput): AppResult<Expense> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val current = store.expenses.value.firstOrNull { it.id == entryId && it.deletedAt == null }
            ?: return failure(AppError.NotFound)
        val trip = store.accessibleTrip(current.tripId) ?: return failure(AppError.NotFound)
        if (current.businessId != trip.businessId) return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.EDIT_EXPENSE))
        }
        val errors = validateExpense(input)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val updated = current.copy(
            category = input.category,
            amountMinor = input.amountMinor,
            note = normalizeOptional(input.note),
            incurredAt = input.incurredAt,
            localUpdatedAt = store.now(),
            syncState = SyncState.PENDING,
            lastSyncError = null,
        )
        store.expenses.value = store.expenses.value.map { if (it.id == entryId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun deleteExpense(entryId: String): AppResult<Unit> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val current = store.expenses.value.firstOrNull { it.id == entryId && it.deletedAt == null }
            ?: return failure(AppError.NotFound)
        val trip = store.accessibleTrip(current.tripId) ?: return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.DELETE_EXPENSE))
        }
        val now = store.now()
        store.expenses.value = store.expenses.value.map {
            if (it.id == entryId) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = SyncState.PENDING,
                lastSyncError = null,
            ) else it
        }
        store.touch()
        return AppResult.Success(Unit)
    }

    override suspend fun addSale(tripId: String, input: SaleInput): AppResult<Sale> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val trip = store.accessibleTrip(tripId) ?: return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.ADD_SALE))
        }
        val errors = validateSale(input)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val now = store.now()
        val entry = Sale(
            id = store.newId(),
            businessId = trip.businessId,
            tripId = trip.id,
            species = normalizeRequired(input.species),
            weightGrams = input.weightGrams,
            buyerName = normalizeOptional(input.buyerName),
            totalAmountMinor = input.totalAmountMinor,
            soldAt = input.soldAt,
            createdAt = now,
            localUpdatedAt = now,
            remoteUpdatedAt = null,
            syncState = SyncState.PENDING,
            lastSyncError = null,
            deletedAt = null,
        )
        store.sales.value = store.sales.value + entry
        store.touch()
        return AppResult.Success(entry)
    }

    override suspend fun updateSale(entryId: String, input: SaleInput): AppResult<Sale> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val current = store.sales.value.firstOrNull { it.id == entryId && it.deletedAt == null }
            ?: return failure(AppError.NotFound)
        val trip = store.accessibleTrip(current.tripId) ?: return failure(AppError.NotFound)
        if (current.businessId != trip.businessId) return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.EDIT_SALE))
        }
        val errors = validateSale(input)
        if (errors.isNotEmpty()) return validationFailure(*errors.toTypedArray())
        val updated = current.copy(
            species = normalizeRequired(input.species),
            weightGrams = input.weightGrams,
            buyerName = normalizeOptional(input.buyerName),
            totalAmountMinor = input.totalAmountMinor,
            soldAt = input.soldAt,
            localUpdatedAt = store.now(),
            syncState = SyncState.PENDING,
            lastSyncError = null,
        )
        store.sales.value = store.sales.value.map { if (it.id == entryId) updated else it }
        store.touch()
        return AppResult.Success(updated)
    }

    override suspend fun deleteSale(entryId: String): AppResult<Unit> {
        val auth = requireCaptain() ?: return failure(AppError.AuthenticationRequired)
        if (!auth.isCaptain) return failure(AppError.PermissionDenied)
        val current = store.sales.value.firstOrNull { it.id == entryId && it.deletedAt == null }
            ?: return failure(AppError.NotFound)
        val trip = store.accessibleTrip(current.tripId) ?: return failure(AppError.NotFound)
        if (!trip.isEditableStatus()) {
            return failure(AppError.InvalidTripState(trip.status, TripOperation.DELETE_SALE))
        }
        val now = store.now()
        store.sales.value = store.sales.value.map {
            if (it.id == entryId) it.copy(
                deletedAt = now,
                localUpdatedAt = now,
                syncState = SyncState.PENDING,
                lastSyncError = null,
            ) else it
        }
        store.touch()
        return AppResult.Success(Unit)
    }

    private data class AuthContext(val userId: String, val isCaptain: Boolean)

    private fun requireCaptain(): AuthContext? {
        val userId = store.currentUserId() ?: return null
        return AuthContext(userId, store.isCaptain())
    }

    private fun validateCatch(input: CatchInput): List<Pair<String, ValidationCode>> {
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        val species = normalizeRequired(input.species)
        if (species.isEmpty()) errors += "species" to ValidationCode.REQUIRED
        if (species.length > 80) errors += "species" to ValidationCode.TOO_LONG
        if (input.weightGrams <= 0L) errors += "weightGrams" to ValidationCode.OUT_OF_RANGE
        val grade = normalizeOptional(input.qualityGrade)
        if (grade != null && grade.length > 32) errors += "qualityGrade" to ValidationCode.TOO_LONG
        val notes = normalizeOptional(input.notes)
        if (notes != null && notes.length > 500) errors += "notes" to ValidationCode.TOO_LONG
        return errors
    }

    private fun validateExpense(input: ExpenseInput): List<Pair<String, ValidationCode>> {
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        if (input.amountMinor <= 0L) errors += "amountMinor" to ValidationCode.OUT_OF_RANGE
        if (input.incurredAt <= 0L) errors += "incurredAt" to ValidationCode.OUT_OF_RANGE
        val note = normalizeOptional(input.note)
        if (note != null && note.length > 300) errors += "note" to ValidationCode.TOO_LONG
        return errors
    }

    private fun validateSale(input: SaleInput): List<Pair<String, ValidationCode>> {
        val errors = mutableListOf<Pair<String, ValidationCode>>()
        val species = normalizeRequired(input.species)
        if (species.isEmpty()) errors += "species" to ValidationCode.REQUIRED
        if (species.length > 80) errors += "species" to ValidationCode.TOO_LONG
        if (input.weightGrams <= 0L) errors += "weightGrams" to ValidationCode.OUT_OF_RANGE
        if (input.totalAmountMinor <= 0L) errors += "totalAmountMinor" to ValidationCode.OUT_OF_RANGE
        if (input.soldAt <= 0L) errors += "soldAt" to ValidationCode.OUT_OF_RANGE
        val buyer = normalizeOptional(input.buyerName)
        if (buyer != null && buyer.length > 80) errors += "buyerName" to ValidationCode.TOO_LONG
        return errors
    }
}
