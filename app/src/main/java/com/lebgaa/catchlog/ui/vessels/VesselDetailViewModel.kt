package com.lebgaa.catchlog.ui.vessels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.ui.auth.screenMessageRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class VesselDetailUiState(
    val vessel: Vessel? = null,
    val role: UserRole? = null,
    val isLoading: Boolean = true,
    val isDeleting: Boolean = false,
    val errorRes: Int? = null,
)

sealed interface VesselDetailEvent {
    data object Deleted : VesselDetailEvent
}

class VesselDetailViewModel(
    private val vesselRepository: VesselRepository,
    membershipProvider: MembershipProvider,
    private val vesselId: String,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(VesselDetailUiState())
    val state: StateFlow<VesselDetailUiState> = _state

    private val _events = Channel<VesselDetailEvent>(Channel.BUFFERED)
    val events: Flow<VesselDetailEvent> = _events.receiveAsFlow()

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            combine(
                vesselRepository.observeVessel(vesselId),
                membershipProvider.observeMembership(),
            ) { vessel, membership -> vessel to membership }
                .collect { (vessel, membership) ->
                    _state.value = _state.value.copy(
                        vessel = vessel,
                        role = membership?.role,
                        isLoading = false,
                    )
                }
        }
    }

    fun deleteVessel() {
        val current = _state.value
        val vessel = current.vessel ?: return
        if (current.isDeleting) return
        _state.value = current.copy(isDeleting = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = vesselRepository.deleteVessel(vessel.id)) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isDeleting = false)
                    _events.send(VesselDetailEvent.Deleted)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isDeleting = false,
                        errorRes = when (result.error) {
                            AppError.VesselInUse -> R.string.vessel_error_in_use
                            else -> result.error.screenMessageRes() ?: R.string.auth_error_unexpected
                        },
                    )
                }
            }
        }
    }

    companion object {
        fun factory(
            vesselRepository: VesselRepository,
            membershipProvider: MembershipProvider,
            vesselId: String,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(VesselDetailViewModel::class.java))
                return VesselDetailViewModel(vesselRepository, membershipProvider, vesselId) as T
            }
        }
    }
}
