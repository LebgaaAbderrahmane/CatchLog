package com.lebgaa.catchlog.workers

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Schedules one unique network-constrained sync worker per authenticated account. */
interface SyncScheduler {
    fun schedule(accountKey: String)
    fun cancel(accountKey: String)
}

class WorkManagerSyncScheduler(
    private val workManager: WorkManager,
) : SyncScheduler {

    override fun schedule(accountKey: String) {
        workManager.enqueueUniqueWork(
            workName(accountKey),
            ExistingWorkPolicy.KEEP,
            buildRequest(),
        )
    }

    override fun cancel(accountKey: String) {
        workManager.cancelUniqueWork(workName(accountKey))
    }

    internal fun buildRequest(): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(TAG)
            .build()

    companion object {
        const val TAG = "catchlog-sync"
        internal const val BACKOFF_SECONDS = 30L

        /** Stable unique-work name derived from account identity without storing/logging tokens. */
        fun workName(accountKey: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(accountKey.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { byte -> "%02x".format(byte) }
            return "catchlog-sync-${hex.take(24)}"
        }
    }
}
