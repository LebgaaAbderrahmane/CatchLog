package com.lebgaa.catchlog.domain.common

/**
 * Runs a business write and its sync-metadata update atomically.
 * Implementations must propagate exceptions so Room can roll back.
 */
interface TransactionRunner {
    suspend fun <T> runInTransaction(block: suspend () -> T): T
}
