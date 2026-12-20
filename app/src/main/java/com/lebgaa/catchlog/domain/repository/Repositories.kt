package com.lebgaa.catchlog.domain.repository

import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CaptainInvite
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseInput
import com.lebgaa.catchlog.domain.model.OwnerRegistrationInput
import com.lebgaa.catchlog.domain.model.CaptainRegistrationInput
import com.lebgaa.catchlog.domain.model.DeleteAccountInput
import com.lebgaa.catchlog.domain.model.ProfileUpdateInput
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SaleInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripReportSnapshot
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    fun observeSession(): Flow<SessionState>
    fun observeProfile(): Flow<UserProfile?>

    suspend fun registerOwner(input: OwnerRegistrationInput): AppResult<Unit>
    suspend fun registerCaptain(input: CaptainRegistrationInput): AppResult<Unit>
    suspend fun login(email: String, password: String): AppResult<Unit>
    suspend fun logout(): AppResult<Unit>

    suspend fun updateProfile(input: ProfileUpdateInput): AppResult<UserProfile>
    suspend fun changePassword(currentPassword: String, newPassword: String): AppResult<Unit>
    suspend fun deleteAccount(input: DeleteAccountInput): AppResult<Unit>
}

interface BusinessRepository {
    fun observeBusiness(): Flow<Business?>
    suspend fun createCaptainInvite(): AppResult<CaptainInvite>
}

interface VesselRepository {
    fun observeVessels(): Flow<List<Vessel>>
    fun observeVessel(vesselId: String): Flow<Vessel?>

    suspend fun createVessel(input: VesselInput): AppResult<Vessel>
    suspend fun updateVessel(vesselId: String, input: VesselInput): AppResult<Vessel>
    suspend fun deleteVessel(vesselId: String): AppResult<Unit>
}

interface TripRepository {
    fun observeTrips(query: TripQuery = TripQuery()): Flow<List<Trip>>
    fun observeTrip(tripId: String): Flow<Trip?>

    suspend fun createTrip(input: TripInput): AppResult<Trip>
    suspend fun updateTrip(tripId: String, input: TripInput): AppResult<Trip>
    suspend fun deleteDraftTrip(tripId: String): AppResult<Unit>
    suspend fun startTrip(tripId: String): AppResult<Trip>
    suspend fun submitTrip(tripId: String): AppResult<Trip>
}

interface TripEntryRepository {
    fun observeEntries(tripId: String): Flow<TripEntries>

    suspend fun addCatch(tripId: String, input: CatchInput): AppResult<CatchEntry>
    suspend fun updateCatch(entryId: String, input: CatchInput): AppResult<CatchEntry>
    suspend fun deleteCatch(entryId: String): AppResult<Unit>

    suspend fun addExpense(tripId: String, input: ExpenseInput): AppResult<Expense>
    suspend fun updateExpense(entryId: String, input: ExpenseInput): AppResult<Expense>
    suspend fun deleteExpense(entryId: String): AppResult<Unit>

    suspend fun addSale(tripId: String, input: SaleInput): AppResult<Sale>
    suspend fun updateSale(entryId: String, input: SaleInput): AppResult<Sale>
    suspend fun deleteSale(entryId: String): AppResult<Unit>
}

interface ReportRepository {
    fun observeTripSummary(tripId: String): Flow<TripFinancialSummary>
    suspend fun getTripReportSnapshot(tripId: String): AppResult<TripReportSnapshot>
}

interface SyncRepository {
    fun observeSyncStatus(): Flow<SyncStatus>
    suspend fun syncNow(): AppResult<SyncSummary>
    suspend fun resolveTripConflict(tripId: String, resolution: ConflictResolution): AppResult<Unit>
}
