package com.lebgaa.catchlog.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class TripListItem(
    val trip: Trip,
    val vesselName: String?,
)

data class TripListUiState(
    val items: List<TripListItem> = emptyList(),
    val role: UserRole? = null,
    val isLoading: Boolean = true,
)

class TripListViewModel(
    tripRepository: TripRepository,
    vesselRepository: VesselRepository,
    membershipProvider: MembershipProvider,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(TripListUiState())
    val state: StateFlow<TripListUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            combine(
                tripRepository.observeTrips(),
                vesselRepository.observeVessels(),
                membershipProvider.observeMembership(),
            ) { trips, vessels, membership ->
                val names = vessels.associate { it.id to it.name }
                TripListUiState(
                    items = trips.map { TripListItem(it, names[it.vesselId]) },
                    role = membership?.role,
                    isLoading = false,
                )
            }.collect { _state.value = it }
        }
    }

    companion object {
        fun factory(
            tripRepository: TripRepository,
            vesselRepository: VesselRepository,
            membershipProvider: MembershipProvider,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(TripListViewModel::class.java))
                return TripListViewModel(tripRepository, vesselRepository, membershipProvider) as T
            }
        }
    }
}
