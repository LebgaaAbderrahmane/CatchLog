package com.lebgaa.catchlog.domain.model

sealed interface SessionState {
    data object Loading : SessionState
    data object Unauthenticated : SessionState
    data class Authenticated(val userId: String, val email: String) : SessionState
}

data class UserProfile(
    val id: String,
    val fullName: String,
    val phone: String?,
    val businessId: String?,
    val role: UserRole?,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
)

data class Business(
    val id: String,
    val ownerId: String,
    val name: String,
    val currencyCode: String,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
)

data class Vessel(
    val id: String,
    val businessId: String,
    val name: String,
    val registrationNumber: String?,
    val notes: String?,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
    val deletedAt: Long?,
)

data class Trip(
    val id: String,
    val businessId: String,
    val tripReference: String,
    val vesselId: String,
    val captainId: String?,
    val captainNameSnapshot: String,
    val status: TripStatus,
    val departureAt: Long,
    val returnAt: Long?,
    val generalArea: String?,
    val notes: String?,
    val submittedAt: Long?,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
    val deletedAt: Long?,
)

data class CatchEntry(
    val id: String,
    val businessId: String,
    val tripId: String,
    val species: String,
    val weightGrams: Long,
    val qualityGrade: String?,
    val notes: String?,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
    val deletedAt: Long?,
)

data class Expense(
    val id: String,
    val businessId: String,
    val tripId: String,
    val category: ExpenseCategory,
    val amountMinor: Long,
    val note: String?,
    val incurredAt: Long,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
    val deletedAt: Long?,
)

data class Sale(
    val id: String,
    val businessId: String,
    val tripId: String,
    val species: String,
    val weightGrams: Long,
    val buyerName: String?,
    val totalAmountMinor: Long,
    val soldAt: Long,
    val createdAt: Long,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long?,
    val syncState: SyncState,
    val lastSyncError: SyncErrorCode?,
    val deletedAt: Long?,
)

data class CaptainInvite(
    val id: String,
    val businessId: String,
    val code: String,
    val expiresAt: Long,
    val usedAt: Long?,
    val usedBy: String?,
)

data class TripEntries(
    val catches: List<CatchEntry> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val sales: List<Sale> = emptyList(),
)

data class TripFinancialSummary(
    val tripId: String,
    val currencyCode: String,
    val totalRevenueMinor: Long,
    val totalOperatingCostMinor: Long,
    val estimatedResultMinor: Long,
    val catchCount: Int,
    val expenseCount: Int,
    val saleCount: Int,
    val totalCatchWeightGrams: Long,
)

data class TripReportSnapshot(
    val trip: Trip,
    val vesselName: String?,
    val entries: TripEntries,
    val summary: TripFinancialSummary,
)

data class SyncStatus(
    val isRunning: Boolean = false,
    val pendingCount: Int = 0,
    val conflictTripIds: Set<String> = emptySet(),
    val lastSuccessfulSyncAt: Long? = null,
    val lastError: SyncErrorCode? = null,
)

data class SyncSummary(
    val pushedCount: Int,
    val pulledCount: Int,
    val pendingCount: Int,
    val conflictTripIds: Set<String>,
    val completedAt: Long,
)
