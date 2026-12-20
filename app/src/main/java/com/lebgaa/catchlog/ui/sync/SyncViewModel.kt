package com.lebgaa.catchlog.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.data.sync.ConnectivityMonitor
import com.lebgaa.catchlog.data.sync.toSyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SyncUiState(
    val status: SyncStatus = SyncStatus(),
    val isOnline: Boolean = true,
    val isManualSyncInFlight: Boolean = false,
) {
    val isSyncing: Boolean get() = status.isRunning || isManualSyncInFlight
}

sealed interface SyncUiEvent {
    data class Completed(
        val pushedCount: Int,
        val pulledCount: Int,
        val pendingCount: Int,
        val conflictCount: Int,
    ) : SyncUiEvent

    data class Failed(val code: SyncErrorCode) : SyncUiEvent
    data object Offline : SyncUiEvent
    data object AlreadyRunning : SyncUiEvent
}

class SyncViewModel(
    private val syncRepository: SyncRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val manualSyncInFlight = MutableStateFlow(false)
    private val scope = workScope ?: viewModelScope

    val state: StateFlow<SyncUiState> = combine(
        syncRepository.observeSyncStatus(),
        connectivityMonitor.observeOnline(),
        manualSyncInFlight,
    ) { status, isOnline, inFlight ->
        SyncUiState(
            status = status,
            isOnline = isOnline,
            isManualSyncInFlight = inFlight,
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SyncUiState(isOnline = connectivityMonitor.isOnline()),
    )

    private val _events = Channel<SyncUiEvent>(Channel.BUFFERED)
    val events: Flow<SyncUiEvent> = _events.receiveAsFlow()

    fun syncNow() {
        if (manualSyncInFlight.value || state.value.status.isRunning) {
            _events.trySend(SyncUiEvent.AlreadyRunning)
            return
        }
        if (!connectivityMonitor.isOnline()) {
            _events.trySend(SyncUiEvent.Offline)
            return
        }
        manualSyncInFlight.value = true
        scope.launch {
            try {
                when (val result = syncRepository.syncNow()) {
                    is AppResult.Success -> {
                        val summary = result.value
                        _events.send(
                            SyncUiEvent.Completed(
                                pushedCount = summary.pushedCount,
                                pulledCount = summary.pulledCount,
                                pendingCount = summary.pendingCount,
                                conflictCount = summary.conflictTripIds.size,
                            ),
                        )
                    }

                    is AppResult.Failure -> {
                        _events.send(
                            SyncUiEvent.Failed(result.error.toSyncErrorCode()),
                        )
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.send(SyncUiEvent.Failed(SyncErrorCode.UNKNOWN))
            } finally {
                manualSyncInFlight.value = false
            }
        }
    }

    companion object {
        fun factory(
            syncRepository: SyncRepository,
            connectivityMonitor: ConnectivityMonitor,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(SyncViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return SyncViewModel(syncRepository, connectivityMonitor) as T
            }
        }
    }
}
