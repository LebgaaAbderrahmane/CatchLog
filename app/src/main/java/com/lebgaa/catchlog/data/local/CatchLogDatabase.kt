package com.lebgaa.catchlog.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.lebgaa.catchlog.data.local.dao.BusinessDao
import com.lebgaa.catchlog.data.local.dao.CatchEntryDao
import com.lebgaa.catchlog.data.local.dao.ExpenseDao
import com.lebgaa.catchlog.data.local.dao.PendingChangesDao
import com.lebgaa.catchlog.data.local.dao.ProfileDao
import com.lebgaa.catchlog.data.local.dao.SaleDao
import com.lebgaa.catchlog.data.local.dao.SyncDao
import com.lebgaa.catchlog.data.local.dao.TripDao
import com.lebgaa.catchlog.data.local.dao.VesselDao
import com.lebgaa.catchlog.data.local.entity.BusinessEntity
import com.lebgaa.catchlog.data.local.entity.CatchEntryEntity
import com.lebgaa.catchlog.data.local.entity.ExpenseEntity
import com.lebgaa.catchlog.data.local.entity.ProfileEntity
import com.lebgaa.catchlog.data.local.entity.SaleEntity
import com.lebgaa.catchlog.data.local.entity.TripEntity
import com.lebgaa.catchlog.data.local.entity.VesselEntity

@Database(
    entities = [
        ProfileEntity::class,
        BusinessEntity::class,
        VesselEntity::class,
        TripEntity::class,
        CatchEntryEntity::class,
        ExpenseEntity::class,
        SaleEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class CatchLogDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun businessDao(): BusinessDao
    abstract fun vesselDao(): VesselDao
    abstract fun tripDao(): TripDao
    abstract fun catchEntryDao(): CatchEntryDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun saleDao(): SaleDao
    abstract fun pendingChangesDao(): PendingChangesDao
    abstract fun syncDao(): SyncDao

    companion object {
        const val DATABASE_NAME = "catchlog.db"

        fun open(context: Context): CatchLogDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CatchLogDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
