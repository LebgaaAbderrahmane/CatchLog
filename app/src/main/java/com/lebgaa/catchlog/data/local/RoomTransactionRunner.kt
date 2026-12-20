package com.lebgaa.catchlog.data.local

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.lebgaa.catchlog.domain.common.TransactionRunner

class RoomTransactionRunner(
    private val database: RoomDatabase,
) : TransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
        database.withTransaction { block() }
}
