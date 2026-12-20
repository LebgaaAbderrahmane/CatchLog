package com.lebgaa.catchlog.domain.common

import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.CancellationException

/**
 * Maps unexpected repository failures to the safe contract error while
 * rethrowing coroutine cancellation.
 */
suspend fun <T> runRepositoryResult(block: suspend () -> AppResult<T>): AppResult<T> =
    try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        AppResult.Failure(AppError.Unexpected)
    }
