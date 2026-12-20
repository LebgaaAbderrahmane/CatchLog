package com.lebgaa.catchlog.ui.sync

import com.lebgaa.catchlog.data.fake.StubSyncRepository
import com.lebgaa.catchlog.data.sync.MutableConnectivityMonitor
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncViewModelTest {

    @Test
    fun onlineSyncRunsOncePreventsDuplicateTapsAndEmitsSummary() = runBlocking {
        val repository = StubSyncRepository(SyncStatus(pendingCount = 2))
        val gate = CompletableDeferred<Unit>()
        repository.onSync = {
            gate.await()
            AppResult.Success(
                SyncSummary(
                    pushedCount = 2,
                    pulledCount = 5,
                    pendingCount = 0,
                    conflictTripIds = emptySet(),
                    completedAt = 1_000L,
                ),
            )
        }
        val monitor = MutableConnectivityMonitor(true)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val viewModel = SyncViewModel(repository, monitor, workScope = scope)
        val events = mutableListOf<SyncUiEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.collect { events += it }
        }
        try {
            assertEquals(2, viewModel.state.value.status.pendingCount)

            viewModel.syncNow()
            assertTrue(viewModel.state.value.isManualSyncInFlight)
            assertEquals(1, repository.syncCalls)

            viewModel.syncNow()
            assertEquals(1, repository.syncCalls)
            waitUntil { events.any { it == SyncUiEvent.AlreadyRunning } }

            gate.complete(Unit)
            waitUntil { !viewModel.state.value.isManualSyncInFlight && events.size >= 2 }
            assertTrue(
                events.any {
                    it == SyncUiEvent.Completed(
                        pushedCount = 2,
                        pulledCount = 5,
                        pendingCount = 0,
                        conflictCount = 0,
                    )
                },
            )
            assertEquals(1, repository.syncCalls)
            assertFalse(viewModel.state.value.isSyncing)
        } finally {
            collector.cancel()
            scope.cancel()
        }
    }

    @Test
    fun offlineSyncShowsOfflineWithoutCallingRepository() = runBlocking {
        val repository = StubSyncRepository(SyncStatus(pendingCount = 1))
        val monitor = MutableConnectivityMonitor(false)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val viewModel = SyncViewModel(repository, monitor, workScope = scope)
        val events = mutableListOf<SyncUiEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.collect { events += it }
        }
        try {
            assertFalse(viewModel.state.value.isOnline)
            viewModel.syncNow()
            waitUntil { events == listOf(SyncUiEvent.Offline) }
            assertEquals(0, repository.syncCalls)
        } finally {
            collector.cancel()
            scope.cancel()
        }
    }

    @Test
    fun failureMapsToSafeSyncErrorCodeAndConflictSummaryCarriesCount() = runBlocking {
        val repository = StubSyncRepository()
        val monitor = MutableConnectivityMonitor(true)
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val viewModel = SyncViewModel(repository, monitor, workScope = scope)
        val events = mutableListOf<SyncUiEvent>()
        val collector = launch(Dispatchers.Unconfined) {
            viewModel.events.collect { events += it }
        }
        try {
            repository.result = AppResult.Failure(AppError.NetworkRequired)
            viewModel.syncNow()
            waitUntil { events == listOf(SyncUiEvent.Failed(SyncErrorCode.NETWORK)) }

            events.clear()
            repository.result = AppResult.Success(
                SyncSummary(
                    pushedCount = 1,
                    pulledCount = 2,
                    pendingCount = 3,
                    conflictTripIds = setOf("trip-1", "trip-2"),
                    completedAt = 1_000L,
                ),
            )
            viewModel.syncNow()
            waitUntil {
                events == listOf(
                    SyncUiEvent.Completed(
                        pushedCount = 1,
                        pulledCount = 2,
                        pendingCount = 3,
                        conflictCount = 2,
                    ),
                )
            }
            assertEquals(2, repository.syncCalls)
        } finally {
            collector.cancel()
            scope.cancel()
        }
    }

    @Test
    fun formatsUtcTimestampAndHeadlineResources() {
        assertEquals("1970-01-01 00:00 UTC", SyncText.formatUtcTimestamp(0L))
        assertEquals(
            com.lebgaa.catchlog.R.string.sync_state_syncing,
            SyncText.headlineRes(SyncUiState(status = SyncStatus(isRunning = true))),
        )
        assertEquals(
            com.lebgaa.catchlog.R.string.sync_error_forbidden,
            SyncText.errorMessageRes(SyncErrorCode.FORBIDDEN),
        )
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(3_000L) {
            while (!condition()) delay(10L)
        }
    }
}
