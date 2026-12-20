package com.lebgaa.catchlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import kotlinx.coroutines.flow.Flow

/**
 * Local queries used by the single dirty-flag sync engine (CL-027).
 * Full-pull merges upsert clean rows by id; there is no cursor/outbox table.
 */
@Dao
interface SyncDao {
    @Query(
        "UPDATE profiles SET sync_state = 'PENDING', last_sync_error = NULL " +
            "WHERE id = :userId AND sync_state = 'SYNCING'",
    )
    suspend fun resetSyncingProfile(userId: String): Int

    @Query(
        "UPDATE vessels SET sync_state = 'PENDING', last_sync_error = NULL " +
            "WHERE business_id = :businessId AND sync_state = 'SYNCING'",
    )
    suspend fun resetSyncingVessels(businessId: String): Int

    @Query(
        "UPDATE trips SET sync_state = 'PENDING', last_sync_error = NULL " +
            "WHERE business_id = :businessId AND sync_state = 'SYNCING'",
    )
    suspend fun resetSyncingTrips(businessId: String): Int

    @Query(
        "UPDATE catch_entries SET sync_state = 'PENDING', last_sync_error = NULL " +
            "WHERE business_id = :businessId AND sync_state = 'SYNCING'",
    )
    suspend fun resetSyncingCatchEntries(businessId: String): Int

    @Query(
        "UPDATE expenses SET sync_state = 'PENDING', last_sync_error = NULL " +
            "WHERE business_id = :businessId AND sync_state = 'SYNCING'",
    )
    suspend fun resetSyncingExpenses(businessId: String): Int

    @Query(
        "UPDATE sales SET sync_state = 'PENDING', last_sync_error = NULL " +
            "WHERE business_id = :businessId AND sync_state = 'SYNCING'",
    )
    suspend fun resetSyncingSales(businessId: String): Int

    @Query(
        "UPDATE profiles SET sync_state = 'SYNCING', last_sync_error = NULL " +
            "WHERE id = :userId AND sync_state IN ('PENDING', 'ERROR')",
    )
    suspend fun markProfileSyncing(userId: String): Int

    @Query(
        "UPDATE vessels SET sync_state = 'SYNCING', last_sync_error = NULL " +
            "WHERE id = :id AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR')",
    )
    suspend fun markVesselSyncing(id: String, businessId: String): Int

    @Query(
        "UPDATE trips SET sync_state = 'SYNCING', last_sync_error = NULL " +
            "WHERE id = :id AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR')",
    )
    suspend fun markTripSyncing(id: String, businessId: String): Int

    @Query(
        "UPDATE catch_entries SET sync_state = 'SYNCING', last_sync_error = NULL " +
            "WHERE id = :id AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR')",
    )
    suspend fun markCatchSyncing(id: String, businessId: String): Int

    @Query(
        "UPDATE expenses SET sync_state = 'SYNCING', last_sync_error = NULL " +
            "WHERE id = :id AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR')",
    )
    suspend fun markExpenseSyncing(id: String, businessId: String): Int

    @Query(
        "UPDATE sales SET sync_state = 'SYNCING', last_sync_error = NULL " +
            "WHERE id = :id AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR')",
    )
    suspend fun markSaleSyncing(id: String, businessId: String): Int

    @Query(
        "SELECT * FROM vessels WHERE business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR') ORDER BY created_at ASC, id ASC",
    )
    suspend fun getDirtyVessels(businessId: String): List<VesselEntity>

    @Query(
        "SELECT * FROM trips WHERE business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR') ORDER BY created_at ASC, id ASC",
    )
    suspend fun getDirtyTrips(businessId: String): List<TripEntity>

    @Query(
        "SELECT * FROM trips WHERE business_id = :businessId ORDER BY created_at ASC, id ASC",
    )
    suspend fun getTripsForBusiness(businessId: String): List<TripEntity>

    @Query(
        "SELECT * FROM catch_entries WHERE business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR') ORDER BY created_at ASC, id ASC",
    )
    suspend fun getDirtyCatchEntries(businessId: String): List<CatchEntryEntity>

    @Query(
        "SELECT * FROM expenses WHERE business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR') ORDER BY created_at ASC, id ASC",
    )
    suspend fun getDirtyExpenses(businessId: String): List<ExpenseEntity>

    @Query(
        "SELECT * FROM sales WHERE business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR') ORDER BY created_at ASC, id ASC",
    )
    suspend fun getDirtySales(businessId: String): List<SaleEntity>

    @Query(
        """
        SELECT DISTINCT id FROM (
            SELECT id FROM trips WHERE sync_state = 'CONFLICT'
            UNION
            SELECT trip_id AS id FROM catch_entries WHERE sync_state = 'CONFLICT'
            UNION
            SELECT trip_id AS id FROM expenses WHERE sync_state = 'CONFLICT'
            UNION
            SELECT trip_id AS id FROM sales WHERE sync_state = 'CONFLICT'
        ) ORDER BY id
        """,
    )
    fun observeConflictTripIds(): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT id FROM (
            SELECT id FROM trips WHERE sync_state = 'CONFLICT'
            UNION
            SELECT trip_id AS id FROM catch_entries WHERE sync_state = 'CONFLICT'
            UNION
            SELECT trip_id AS id FROM expenses WHERE sync_state = 'CONFLICT'
            UNION
            SELECT trip_id AS id FROM sales WHERE sync_state = 'CONFLICT'
        ) ORDER BY id
        """,
    )
    suspend fun getConflictTripIds(): List<String>

    @Query(
        "UPDATE trips SET sync_state = 'CONFLICT', last_sync_error = 'CONFLICT' " +
            "WHERE id = :tripId AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR', 'SYNCING')",
    )
    suspend fun markTripConflict(tripId: String, businessId: String): Int

    @Query(
        "UPDATE catch_entries SET sync_state = 'CONFLICT', last_sync_error = 'CONFLICT' " +
            "WHERE trip_id = :tripId AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR', 'SYNCING')",
    )
    suspend fun markTripCatchConflicts(tripId: String, businessId: String): Int

    @Query(
        "UPDATE expenses SET sync_state = 'CONFLICT', last_sync_error = 'CONFLICT' " +
            "WHERE trip_id = :tripId AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR', 'SYNCING')",
    )
    suspend fun markTripExpenseConflicts(tripId: String, businessId: String): Int

    @Query(
        "UPDATE sales SET sync_state = 'CONFLICT', last_sync_error = 'CONFLICT' " +
            "WHERE trip_id = :tripId AND business_id = :businessId " +
            "AND sync_state IN ('PENDING', 'ERROR', 'SYNCING')",
    )
    suspend fun markTripSaleConflicts(tripId: String, businessId: String): Int

    @Query(
        "SELECT * FROM catch_entries WHERE trip_id = :tripId AND sync_state = 'CONFLICT'",
    )
    suspend fun getConflictCatchEntriesForTrip(tripId: String): List<CatchEntryEntity>

    @Query(
        "SELECT * FROM expenses WHERE trip_id = :tripId AND sync_state = 'CONFLICT'",
    )
    suspend fun getConflictExpensesForTrip(tripId: String): List<ExpenseEntity>

    @Query(
        "SELECT * FROM sales WHERE trip_id = :tripId AND sync_state = 'CONFLICT'",
    )
    suspend fun getConflictSalesForTrip(tripId: String): List<SaleEntity>

    @Query("DELETE FROM catch_entries WHERE trip_id = :tripId")
    suspend fun deleteCatchEntriesForTrip(tripId: String): Int

    @Query("DELETE FROM expenses WHERE trip_id = :tripId")
    suspend fun deleteExpensesForTrip(tripId: String): Int

    @Query("DELETE FROM sales WHERE trip_id = :tripId")
    suspend fun deleteSalesForTrip(tripId: String): Int

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTripById(tripId: String): Int
}
