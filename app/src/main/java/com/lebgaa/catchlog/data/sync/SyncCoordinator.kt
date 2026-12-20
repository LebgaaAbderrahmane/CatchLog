package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.workers.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Bridges authenticated session + local dirty data to [SyncScheduler].
 * - Schedules on authenticated app start and after relevant local edits.
 * - Cancels the previous account's queued work on logout or account switch.
 * - Never runs work while signed out; WorkManager re-checks session through syncNow().
 */
class SyncCoordinator(
    private val authRepository: AuthRepository,
    private val pendingChangesRepository: PendingChangesRepository,
    private val localChanges: Flow<Unit>,
    private val scheduler: SyncScheduler,
    private val scope: CoroutineScope,
) {
    private var activeAccountKey: String? = null
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            combine(
                authRepository.observeSession(),
                pendingChangesRepository.observePendingCount(),
                localChanges,
            ) { session, pendingCount, _ -> session to pendingCount }
                .collect { (session, pendingCount) ->
                    val accountKey = (session as? SessionState.Authenticated)?.userId
                    when {
                        accountKey == null -> {
                            activeAccountKey?.let { previous -> scheduler.cancel(previous) }
                            activeAccountKey = null
                        }

                        accountKey != activeAccountKey -> {
                            activeAccountKey?.let { previous -> scheduler.cancel(previous) }
                            activeAccountKey = accountKey
                            scheduler.schedule(accountKey)
                        }

                        pendingCount > 0 -> scheduler.schedule(accountKey)
                    }
                }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
