package com.lebgaa.catchlog.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole

@Entity(
    tableName = "profiles",
    indices = [Index(value = ["business_id"])],
)
data class ProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "full_name")
    val fullName: String,
    @ColumnInfo(name = "phone")
    val phone: String? = null,
    @ColumnInfo(name = "business_id")
    val businessId: String? = null,
    @ColumnInfo(name = "role")
    val role: UserRole? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
)

@Entity(
    tableName = "businesses",
    indices = [Index(value = ["owner_id"], unique = true)],
)
data class BusinessEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "owner_id")
    val ownerId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
)

@Entity(
    tableName = "vessels",
    indices = [
        Index(value = ["business_id"]),
        Index(value = ["business_id", "deleted_at"]),
    ],
)
data class VesselEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "business_id")
    val businessId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "registration_number")
    val registrationNumber: String? = null,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "trips",
    foreignKeys = [
        ForeignKey(
            entity = VesselEntity::class,
            parentColumns = ["id"],
            childColumns = ["vessel_id"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["business_id"]),
        Index(value = ["vessel_id"]),
        Index(value = ["captain_id"]),
        Index(value = ["business_id", "deleted_at"]),
        Index(value = ["business_id", "status", "departure_at"]),
        Index(value = ["business_id", "captain_id", "deleted_at"]),
    ],
)
data class TripEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "business_id")
    val businessId: String,
    @ColumnInfo(name = "trip_reference")
    val tripReference: String,
    @ColumnInfo(name = "vessel_id")
    val vesselId: String,
    @ColumnInfo(name = "captain_id")
    val captainId: String?,
    @ColumnInfo(name = "captain_name_snapshot")
    val captainNameSnapshot: String,
    @ColumnInfo(name = "status")
    val status: TripStatus,
    @ColumnInfo(name = "departure_at")
    val departureAt: Long,
    @ColumnInfo(name = "return_at")
    val returnAt: Long? = null,
    @ColumnInfo(name = "general_area")
    val generalArea: String? = null,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    @ColumnInfo(name = "submitted_at")
    val submittedAt: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "catch_entries",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["trip_id"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["business_id"]),
        Index(value = ["trip_id"]),
        Index(value = ["trip_id", "deleted_at"]),
    ],
)
data class CatchEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "business_id")
    val businessId: String,
    @ColumnInfo(name = "trip_id")
    val tripId: String,
    @ColumnInfo(name = "species")
    val species: String,
    @ColumnInfo(name = "weight_grams")
    val weightGrams: Long,
    @ColumnInfo(name = "quality_grade")
    val qualityGrade: String? = null,
    @ColumnInfo(name = "notes")
    val notes: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["trip_id"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["business_id"]),
        Index(value = ["trip_id"]),
        Index(value = ["trip_id", "deleted_at"]),
    ],
)
data class ExpenseEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "business_id")
    val businessId: String,
    @ColumnInfo(name = "trip_id")
    val tripId: String,
    @ColumnInfo(name = "category")
    val category: ExpenseCategory,
    @ColumnInfo(name = "amount_minor")
    val amountMinor: Long,
    @ColumnInfo(name = "note")
    val note: String? = null,
    @ColumnInfo(name = "incurred_at")
    val incurredAt: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["trip_id"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["business_id"]),
        Index(value = ["trip_id"]),
        Index(value = ["trip_id", "deleted_at"]),
    ],
)
data class SaleEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "business_id")
    val businessId: String,
    @ColumnInfo(name = "trip_id")
    val tripId: String,
    @ColumnInfo(name = "species")
    val species: String,
    @ColumnInfo(name = "weight_grams")
    val weightGrams: Long,
    @ColumnInfo(name = "buyer_name")
    val buyerName: String? = null,
    @ColumnInfo(name = "total_amount_minor")
    val totalAmountMinor: Long,
    @ColumnInfo(name = "sold_at")
    val soldAt: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "local_updated_at")
    val localUpdatedAt: Long,
    @ColumnInfo(name = "remote_updated_at")
    val remoteUpdatedAt: Long? = null,
    @ColumnInfo(name = "sync_state")
    val syncState: SyncState = SyncState.CLEAN,
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: SyncErrorCode? = null,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long? = null,
)
