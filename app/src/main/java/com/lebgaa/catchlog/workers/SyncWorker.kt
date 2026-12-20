package com.lebgaa.catchlog.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lebgaa.catchlog.CatchLogApplication
import com.lebgaa.catchlog.data.sync.toSyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.result.AppResult

/**
 * Single WorkManager entry point delegating to SyncRepository.syncNow().
 * Transient network/unknown failures back off retryably; deterministic auth,
 * permission, validation, and conflict failures stop automatic retry.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? CatchLogApplication ?: return Result.failure()
        return when (val result = application.container.syncRepository.syncNow()) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure -> when (result.error.toSyncErrorCode()) {
                SyncErrorCode.NETWORK,
                SyncErrorCode.UNKNOWN,
                -> Result.retry()

                SyncErrorCode.AUTH,
                SyncErrorCode.FORBIDDEN,
                SyncErrorCode.VALIDATION,
                SyncErrorCode.CONFLICT,
                -> Result.failure()
            }
        }
    }
}
