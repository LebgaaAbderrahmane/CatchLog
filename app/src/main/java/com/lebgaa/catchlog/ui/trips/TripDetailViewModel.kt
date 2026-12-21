package com.lebgaa.catchlog.ui.trips

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.common.ActiveMembership
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripEntries
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.TripOperation
import com.lebgaa.catchlog.report.TripCsvExporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class TripDetailUiState(
    val trip: Trip? = null,
    val vesselName: String? = null,
    val membership: ActiveMembership? = null,
    val summary: TripFinancialSummary? = null,
    val entries: TripEntries = TripEntries(),
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val isExporting: Boolean = false,
    val hasConflict: Boolean = false,
    val isResolvingConflict: Boolean = false,
    @param:StringRes val errorRes: Int? = null,
    @param:StringRes val exportErrorRes: Int? = null,
    @param:StringRes val conflictErrorRes: Int? = null,
) {
    val isAssignedCaptain: Boolean
        get() = membership?.role == UserRole.CAPTAIN &&
            trip?.captainId == membership.userId &&
            trip?.businessId == membership.businessId

    val canEdit: Boolean get() = isAssignedCaptain && trip?.status in setOf(TripStatus.DRAFT, TripStatus.ACTIVE)
    val canDelete: Boolean get() = isAssignedCaptain && trip?.status == TripStatus.DRAFT
    val canStart: Boolean get() = isAssignedCaptain && trip?.status == TripStatus.DRAFT
    val canSubmit: Boolean get() = isAssignedCaptain && trip?.status == TripStatus.ACTIVE
    val canEditEntries: Boolean
        get() = isAssignedCaptain && trip?.status in setOf(TripStatus.DRAFT, TripStatus.ACTIVE)
    val canKeepLocalConflict: Boolean
        get() = hasConflict && isAssignedCaptain && trip?.status != TripStatus.SUBMITTED
    val canUseServerConflict: Boolean get() = hasConflict && isAssignedCaptain
}

sealed interface TripDetailEvent {
    data object Deleted : TripDetailEvent
    data class ExportReady(val fileName: String) : TripDetailEvent
    data class ConflictResolved(val resolution: ConflictResolution) : TripDetailEvent
}

class TripDetailViewModel(
    private val tripRepository: TripRepository,
    private val vesselRepository: VesselRepository,
    private val reportRepository: ReportRepository,
    private val membershipProvider: MembershipProvider,
    private val tripId: String,
    private val workScope: CoroutineScope? = null,
    private val syncRepository: SyncRepository? = null,
    private val tripEntryRepository: TripEntryRepository? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(TripDetailUiState())
    val state: StateFlow<TripDetailUiState> = _state

    private val _events = Channel<TripDetailEvent>(Channel.BUFFERED)
    val events: Flow<TripDetailEvent> = _events.receiveAsFlow()

    private var pendingCsv: String? = null

    init {
        val scope = workScope ?: viewModelScope
        val conflictFlow = syncRepository?.observeSyncStatus()
            ?.map { status -> tripId in status.conflictTripIds }
            ?: flowOf(false)
        val entriesFlow = tripEntryRepository?.observeEntries(tripId) ?: flowOf(TripEntries())
        val snapshotFlow = combine(
            tripRepository.observeTrip(tripId),
            vesselRepository.observeVessels(),
            reportRepository.observeTripSummary(tripId),
            membershipProvider.observeMembership(),
            conflictFlow,
        ) { trip, vessels, summary, membership, hasConflict ->
            TripDetailSnapshot(trip, vessels, summary, membership, hasConflict)
        }
        scope.launch {
            snapshotFlow.combine(entriesFlow) { snapshot, entries ->
                snapshot to entries
            }.collect { (snapshot, entries) ->
                _state.value = _state.value.copy(
                    trip = snapshot.trip,
                    vesselName = snapshot.vessels.firstOrNull {
                        it.id == snapshot.trip?.vesselId
                    }?.name,
                    summary = snapshot.summary,
                    entries = entries,
                    membership = snapshot.membership,
                    hasConflict = snapshot.hasConflict,
                    isLoading = false,
                )
            }
        }
    }

    fun keepLocalConflict() = resolveConflict(ConflictResolution.KEEP_LOCAL)

    fun useServerConflict() = resolveConflict(ConflictResolution.USE_SERVER)

    private fun resolveConflict(resolution: ConflictResolution) {
        val current = _state.value
        if (current.isResolvingConflict) return
        val repository = syncRepository ?: return
        val trip = current.trip ?: return
        if (!current.isAssignedCaptain) {
            _state.value = current.copy(
                conflictErrorRes = R.string.trip_conflict_error_permission,
            )
            return
        }
        if (resolution == ConflictResolution.KEEP_LOCAL && trip.status == TripStatus.SUBMITTED) {
            _state.value = current.copy(
                conflictErrorRes = R.string.trip_conflict_keep_local_blocked_submitted,
            )
            return
        }
        _state.value = current.copy(
            isResolvingConflict = true,
            conflictErrorRes = null,
        )
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = repository.resolveTripConflict(tripId, resolution)) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(
                        isResolvingConflict = false,
                        conflictErrorRes = null,
                    )
                    _events.send(TripDetailEvent.ConflictResolved(resolution))
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isResolvingConflict = false,
                        conflictErrorRes = conflictFailureRes(result.error),
                    )
                }
            }
        }
    }

    private fun conflictFailureRes(error: AppError): Int = when (error) {
        is AppError.InvalidTripState -> R.string.trip_conflict_keep_local_blocked
        AppError.PermissionDenied,
        AppError.AuthenticationRequired,
        -> R.string.trip_conflict_error_permission

        AppError.NotFound,
        is AppError.Conflict,
        -> R.string.trip_conflict_error_not_found

        AppError.NetworkRequired -> R.string.auth_error_network_required
        is AppError.Sync -> when (error.reason) {
            SyncErrorCode.NETWORK -> R.string.auth_error_network_required
            SyncErrorCode.AUTH -> R.string.auth_error_authentication_required
            SyncErrorCode.FORBIDDEN -> R.string.auth_error_permission_denied
            else -> R.string.trip_conflict_error_generic
        }

        else -> R.string.trip_conflict_error_generic
    }

    fun deleteTrip() = mutate(TripOperation.DELETE_TRIP) {
        when (val result = tripRepository.deleteDraftTrip(tripId)) {
            is AppResult.Success -> {
                _state.value = _state.value.copy(isMutating = false)
                _events.send(TripDetailEvent.Deleted)
            }

            is AppResult.Failure -> setMutationError(result.error, TripOperation.DELETE_TRIP)
        }
    }

    fun startTrip() = mutate(TripOperation.START_TRIP) {
        when (val result = tripRepository.startTrip(tripId)) {
            is AppResult.Success -> _state.value = _state.value.copy(isMutating = false)
            is AppResult.Failure -> setMutationError(result.error, TripOperation.START_TRIP)
        }
    }

    fun submitTrip() = mutate(TripOperation.SUBMIT_TRIP) {
        when (val result = tripRepository.submitTrip(tripId)) {
            is AppResult.Success -> _state.value = _state.value.copy(isMutating = false)
            is AppResult.Failure -> setMutationError(result.error, TripOperation.SUBMIT_TRIP)
        }
    }

    fun createExport() {
        val current = _state.value
        if (current.isExporting || current.trip == null) return
        _state.value = current.copy(isExporting = true, exportErrorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = reportRepository.getTripReportSnapshot(tripId)) {
                is AppResult.Success -> {
                    val snapshot = result.value
                    pendingCsv = TripCsvExporter.export(snapshot)
                    _state.value = _state.value.copy(isExporting = false, exportErrorRes = null)
                    _events.send(
                        TripDetailEvent.ExportReady(
                            "catchlog-${snapshot.trip.tripReference.lowercase()}.csv",
                        ),
                    )
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isExporting = false,
                        exportErrorRes = exportFailureRes(result.error),
                    )
                }
            }
        }
    }

    fun pendingExportCsv(): String? = pendingCsv

    fun clearPendingExport() {
        pendingCsv = null
    }

    fun setExporting(exporting: Boolean) {
        _state.value = _state.value.copy(isExporting = exporting)
    }

    fun onExportWriteFinished(success: Boolean) {
        _state.value = _state.value.copy(
            isExporting = false,
            exportErrorRes = if (success) null else R.string.trip_export_failed,
        )
    }

    private fun exportFailureRes(error: AppError): Int = when (error) {
        AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
        AppError.PermissionDenied -> R.string.auth_error_permission_denied
        AppError.NotFound -> R.string.trip_not_found
        else -> R.string.trip_export_failed
    }

    private fun mutate(operation: TripOperation, block: suspend () -> Unit) {
        if (_state.value.isMutating) return
        _state.value = _state.value.copy(isMutating = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch { block() }
    }

    private fun setMutationError(error: AppError, operation: TripOperation) {
        _state.value = _state.value.copy(
            isMutating = false,
            errorRes = when (error) {
                is AppError.Validation -> when (operation) {
                    TripOperation.SUBMIT_TRIP -> R.string.trip_error_submission_required
                    TripOperation.START_TRIP -> R.string.trip_error_start_invalid
                    else -> R.string.validation_invalid_format
                }

                is AppError.InvalidTripState -> R.string.trip_error_mutation
                AppError.NotFound -> R.string.trip_not_found
                AppError.NetworkRequired -> R.string.auth_error_network_required
                AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
                AppError.PermissionDenied -> R.string.auth_error_permission_denied
                else -> R.string.auth_error_unexpected
            },
        )
    }

    private data class TripDetailSnapshot(
        val trip: Trip?,
        val vessels: List<com.lebgaa.catchlog.domain.model.Vessel>,
        val summary: TripFinancialSummary?,
        val membership: ActiveMembership?,
        val hasConflict: Boolean,
    )

    companion object {
        fun factory(
            tripRepository: TripRepository,
            vesselRepository: VesselRepository,
            reportRepository: ReportRepository,
            membershipProvider: MembershipProvider,
            tripId: String,
            syncRepository: SyncRepository? = null,
            tripEntryRepository: TripEntryRepository? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(TripDetailViewModel::class.java))
                return TripDetailViewModel(
                    tripRepository,
                    vesselRepository,
                    reportRepository,
                    membershipProvider,
                    tripId,
                    syncRepository = syncRepository,
                    tripEntryRepository = tripEntryRepository,
                ) as T
            }
        }
    }
}
