package com.lebgaa.catchlog.ui.vessels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.VesselRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class VesselListUiState(
    val vessels: List<Vessel> = emptyList(),
    val role: UserRole? = null,
    val isLoading: Boolean = true,
)

class VesselListViewModel(
    vesselRepository: VesselRepository,
    membershipProvider: MembershipProvider,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(VesselListUiState())
    val state: StateFlow<VesselListUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            combine(
                vesselRepository.observeVessels(),
                membershipProvider.observeMembership(),
            ) { vessels, membership ->
                VesselListUiState(
                    vessels = vessels,
                    role = membership?.role,
                    isLoading = false,
                )
            }.collect { _state.value = it }
        }
    }

    companion object {
        fun factory(
            vesselRepository: VesselRepository,
            membershipProvider: MembershipProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(VesselListViewModel::class.java))
                return VesselListViewModel(vesselRepository, membershipProvider) as T
            }
        }
    }
}
