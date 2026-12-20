package com.lebgaa.catchlog.data.local

import androidx.room.TypeConverter
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole

class Converters {
    @TypeConverter
    fun fromUserRole(value: UserRole): String = value.name

    @TypeConverter
    fun toUserRole(value: String): UserRole = UserRole.valueOf(value)

    @TypeConverter
    fun fromTripStatus(value: TripStatus): String = value.name

    @TypeConverter
    fun toTripStatus(value: String): TripStatus = TripStatus.valueOf(value)

    @TypeConverter
    fun fromExpenseCategory(value: ExpenseCategory): String = value.name

    @TypeConverter
    fun toExpenseCategory(value: String): ExpenseCategory = ExpenseCategory.valueOf(value)

    @TypeConverter
    fun fromSyncState(value: SyncState): String = value.name

    @TypeConverter
    fun toSyncState(value: String): SyncState = SyncState.valueOf(value)

    @TypeConverter
    fun fromSyncErrorCode(value: SyncErrorCode): String = value.name

    @TypeConverter
    fun toSyncErrorCode(value: String): SyncErrorCode = SyncErrorCode.valueOf(value)
}
