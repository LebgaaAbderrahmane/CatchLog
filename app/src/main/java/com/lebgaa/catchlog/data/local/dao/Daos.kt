package com.lebgaa.catchlog.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity
import com.lebgaa.catchlog.data.local.query.CatchAggregate
import com.lebgaa.catchlog.data.local.query.ExpenseAggregate
import com.lebgaa.catchlog.data.local.query.SaleAggregate
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles WHERE id = :profileId LIMIT 1")
    fun observeById(profileId: String): Flow<ProfileEntity?>

    @Query("SELECT * FROM profiles WHERE id = :profileId LIMIT 1")
    suspend fun getById(profileId: String): ProfileEntity?

    @Upsert
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles")
    suspend fun clear()
}

@Dao
interface BusinessDao {
    @Query("SELECT * FROM businesses WHERE id = :businessId LIMIT 1")
    fun observeById(businessId: String): Flow<BusinessEntity?>

    @Query("SELECT * FROM businesses WHERE id = :businessId LIMIT 1")
    suspend fun getById(businessId: String): BusinessEntity?

    @Upsert
    suspend fun upsert(business: BusinessEntity)

    @Query("DELETE FROM businesses")
    suspend fun clear()
}

@Dao
interface VesselDao {
    @Query(
        """
        SELECT * FROM vessels
        WHERE business_id = :businessId AND deleted_at IS NULL
        ORDER BY name COLLATE NOCASE ASC, id ASC
        """,
    )
    fun observeActive(businessId: String): Flow<List<VesselEntity>>

    @Query(
        """
        SELECT * FROM vessels
        WHERE id = :vesselId AND business_id = :businessId AND deleted_at IS NULL
        LIMIT 1
        """,
    )
    fun observeActiveById(businessId: String, vesselId: String): Flow<VesselEntity?>

    @Query("SELECT * FROM vessels WHERE id = :vesselId LIMIT 1")
    suspend fun getById(vesselId: String): VesselEntity?

    @Query(
        """
        SELECT * FROM vessels
        WHERE business_id = :businessId
          AND deleted_at IS NULL
          AND lower(name) = lower(:vesselName)
        LIMIT 1
        """,
    )
    suspend fun findActiveByName(businessId: String, vesselName: String): VesselEntity?

    @Query(
        """
        SELECT * FROM vessels
        WHERE business_id = :businessId
          AND deleted_at IS NULL
          AND lower(name) = lower(:vesselName)
          AND id != :excludeVesselId
        LIMIT 1
        """,
    )
    suspend fun findOtherActiveByName(
        businessId: String,
        vesselName: String,
        excludeVesselId: String,
    ): VesselEntity?

    @Upsert
    suspend fun upsert(vessel: VesselEntity)

    @Query("DELETE FROM vessels")
    suspend fun clear()
}

@Dao
interface TripDao {
    @Query(
        """
        SELECT * FROM trips
        WHERE business_id = :businessId AND deleted_at IS NULL
        ORDER BY departure_at DESC, id ASC
        """,
    )
    fun observeForOwner(businessId: String): Flow<List<TripEntity>>

    @Query(
        """
        SELECT * FROM trips
        WHERE business_id = :businessId
          AND captain_id = :captainId
          AND deleted_at IS NULL
        ORDER BY departure_at DESC, id ASC
        """,
    )
    fun observeForCaptain(businessId: String, captainId: String): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :tripId AND deleted_at IS NULL LIMIT 1")
    fun observeActiveById(tripId: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE id = :tripId LIMIT 1")
    suspend fun getById(tripId: String): TripEntity?

    @Query("SELECT COUNT(*) FROM trips WHERE vessel_id = :vesselId AND deleted_at IS NULL")
    suspend fun countActiveByVessel(vesselId: String): Int

    @Upsert
    suspend fun upsert(trip: TripEntity)

    @Query("DELETE FROM trips")
    suspend fun clear()
}

@Dao
interface CatchEntryDao {
    @Query(
        """
        SELECT * FROM catch_entries
        WHERE trip_id = :tripId AND deleted_at IS NULL
        ORDER BY created_at ASC, id ASC
        """,
    )
    fun observeActiveByTrip(tripId: String): Flow<List<CatchEntryEntity>>

    @Query(
        """
        SELECT * FROM catch_entries
        WHERE trip_id = :tripId AND deleted_at IS NULL
        ORDER BY created_at ASC, id ASC
        """,
    )
    suspend fun getActiveByTrip(tripId: String): List<CatchEntryEntity>

    @Query(
        """
        SELECT COUNT(*) AS catch_count,
               COALESCE(SUM(weight_grams), 0) AS total_weight_grams
        FROM catch_entries
        WHERE trip_id = :tripId AND deleted_at IS NULL
        """,
    )
    fun observeAggregate(tripId: String): Flow<CatchAggregate>

    @Query("SELECT * FROM catch_entries WHERE id = :entryId LIMIT 1")
    suspend fun getById(entryId: String): CatchEntryEntity?

    @Upsert
    suspend fun upsert(entry: CatchEntryEntity)

    @Query("DELETE FROM catch_entries")
    suspend fun clear()
}

@Dao
interface ExpenseDao {
    @Query(
        """
        SELECT * FROM expenses
        WHERE trip_id = :tripId AND deleted_at IS NULL
        ORDER BY created_at ASC, id ASC
        """,
    )
    fun observeActiveByTrip(tripId: String): Flow<List<ExpenseEntity>>

    @Query(
        """
        SELECT * FROM expenses
        WHERE trip_id = :tripId AND deleted_at IS NULL
        ORDER BY created_at ASC, id ASC
        """,
    )
    suspend fun getActiveByTrip(tripId: String): List<ExpenseEntity>

    @Query(
        """
        SELECT COUNT(*) AS expense_count,
               COALESCE(SUM(amount_minor), 0) AS total_amount_minor
        FROM expenses
        WHERE trip_id = :tripId AND deleted_at IS NULL
        """,
    )
    fun observeAggregate(tripId: String): Flow<ExpenseAggregate>

    @Query("SELECT * FROM expenses WHERE id = :entryId LIMIT 1")
    suspend fun getById(entryId: String): ExpenseEntity?

    @Upsert
    suspend fun upsert(entry: ExpenseEntity)

    @Query("DELETE FROM expenses")
    suspend fun clear()
}

@Dao
interface SaleDao {
    @Query(
        """
        SELECT * FROM sales
        WHERE trip_id = :tripId AND deleted_at IS NULL
        ORDER BY created_at ASC, id ASC
        """,
    )
    fun observeActiveByTrip(tripId: String): Flow<List<SaleEntity>>

    @Query(
        """
        SELECT * FROM sales
        WHERE trip_id = :tripId AND deleted_at IS NULL
        ORDER BY created_at ASC, id ASC
        """,
    )
    suspend fun getActiveByTrip(tripId: String): List<SaleEntity>

    @Query(
        """
        SELECT COUNT(*) AS sale_count,
               COALESCE(SUM(total_amount_minor), 0) AS total_amount_minor
        FROM sales
        WHERE trip_id = :tripId AND deleted_at IS NULL
        """,
    )
    fun observeAggregate(tripId: String): Flow<SaleAggregate>

    @Query("SELECT * FROM sales WHERE id = :entryId LIMIT 1")
    suspend fun getById(entryId: String): SaleEntity?

    @Upsert
    suspend fun upsert(entry: SaleEntity)

    @Query("DELETE FROM sales")
    suspend fun clear()
}
