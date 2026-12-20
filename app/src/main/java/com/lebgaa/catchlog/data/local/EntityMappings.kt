package com.lebgaa.catchlog.data.local

import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.Vessel

fun ProfileEntity.toDomain(): UserProfile = UserProfile(
    id = id,
    fullName = fullName,
    phone = phone,
    businessId = businessId,
    role = role,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
)

fun UserProfile.toEntity(): ProfileEntity = ProfileEntity(
    id = id,
    fullName = fullName,
    phone = phone,
    businessId = businessId,
    role = role,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
)

fun BusinessEntity.toDomain(): Business = Business(
    id = id,
    ownerId = ownerId,
    name = name,
    currencyCode = currencyCode,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
)

fun Business.toEntity(): BusinessEntity = BusinessEntity(
    id = id,
    ownerId = ownerId,
    name = name,
    currencyCode = currencyCode,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
)

fun VesselEntity.toDomain(): Vessel = Vessel(
    id = id,
    businessId = businessId,
    name = name,
    registrationNumber = registrationNumber,
    notes = notes,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun Vessel.toEntity(): VesselEntity = VesselEntity(
    id = id,
    businessId = businessId,
    name = name,
    registrationNumber = registrationNumber,
    notes = notes,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun TripEntity.toDomain(): Trip = Trip(
    id = id,
    businessId = businessId,
    tripReference = tripReference,
    vesselId = vesselId,
    captainId = captainId,
    captainNameSnapshot = captainNameSnapshot,
    status = status,
    departureAt = departureAt,
    returnAt = returnAt,
    generalArea = generalArea,
    notes = notes,
    submittedAt = submittedAt,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun Trip.toEntity(): TripEntity = TripEntity(
    id = id,
    businessId = businessId,
    tripReference = tripReference,
    vesselId = vesselId,
    captainId = captainId,
    captainNameSnapshot = captainNameSnapshot,
    status = status,
    departureAt = departureAt,
    returnAt = returnAt,
    generalArea = generalArea,
    notes = notes,
    submittedAt = submittedAt,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun CatchEntryEntity.toDomain(): CatchEntry = CatchEntry(
    id = id,
    businessId = businessId,
    tripId = tripId,
    species = species,
    weightGrams = weightGrams,
    qualityGrade = qualityGrade,
    notes = notes,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun CatchEntry.toEntity(): CatchEntryEntity = CatchEntryEntity(
    id = id,
    businessId = businessId,
    tripId = tripId,
    species = species,
    weightGrams = weightGrams,
    qualityGrade = qualityGrade,
    notes = notes,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun ExpenseEntity.toDomain(): Expense = Expense(
    id = id,
    businessId = businessId,
    tripId = tripId,
    category = category,
    amountMinor = amountMinor,
    note = note,
    incurredAt = incurredAt,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun Expense.toEntity(): ExpenseEntity = ExpenseEntity(
    id = id,
    businessId = businessId,
    tripId = tripId,
    category = category,
    amountMinor = amountMinor,
    note = note,
    incurredAt = incurredAt,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun SaleEntity.toDomain(): Sale = Sale(
    id = id,
    businessId = businessId,
    tripId = tripId,
    species = species,
    weightGrams = weightGrams,
    buyerName = buyerName,
    totalAmountMinor = totalAmountMinor,
    soldAt = soldAt,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)

fun Sale.toEntity(): SaleEntity = SaleEntity(
    id = id,
    businessId = businessId,
    tripId = tripId,
    species = species,
    weightGrams = weightGrams,
    buyerName = buyerName,
    totalAmountMinor = totalAmountMinor,
    soldAt = soldAt,
    createdAt = createdAt,
    localUpdatedAt = localUpdatedAt,
    remoteUpdatedAt = remoteUpdatedAt,
    syncState = syncState,
    lastSyncError = lastSyncError,
    deletedAt = deletedAt,
)
