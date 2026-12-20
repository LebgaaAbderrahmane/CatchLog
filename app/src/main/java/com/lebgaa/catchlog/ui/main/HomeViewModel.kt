package com.lebgaa.catchlog.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.sync.ConnectivityMonitor
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class HomeTripItem(
    val trip: Trip,
    val vesselName: String?,
)

data class HomeUiState(
    val fullName: String = "",
    val businessName: String = "",
    val currencyCode: String = "",
    val role: UserRole? = null,
    val totalTrips: Int = 0,
    val draftTrips: Int = 0,
    val activeTrips: Int = 0,
    val submittedTrips: Int = 0,
    val vesselCount: Int = 0,
    val pendingCount: Int = 0,
    val conflictCount: Int = 0,
    val syncStatus: SyncStatus = SyncStatus(),
    val isOnline: Boolean = true,
    val recentTrips: List<HomeTripItem> = emptyList(),
    val featuredTrip: HomeTripItem? = null,
    val isLoading: Boolean = true,
) {
    val initials: String
        get() = fullName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "?" }
}

class HomeViewModel(
    private val tripRepository: TripRepository,
    private val vesselRepository: VesselRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
    private val syncRepository: SyncRepository,
    private val pendingChangesRepository: PendingChangesRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        val baseFlow = combine(
            tripRepository.observeTrips(TripQuery(sort = TripSort.RECENTLY_UPDATED)),
            vesselRepository.observeVessels(),
            businessRepository.observeBusiness(),
            authRepository.observeProfile(),
        ) { trips, vessels, business, profile ->
            BaseSnapshot(trips, vessels, business, profile)
        }
        scope.launch {
            baseFlow
                .combine(syncRepository.observeSyncStatus()) { base, sync -> base.copy(sync = sync) }
                .combine(pendingChangesRepository.observePendingCount()) { base, pending ->
                    base.copy(localPending = pending)
                }
                .combine(connectivityMonitor.observeOnline()) { base, online ->
                    base.copy(isOnline = online)
                }
                .collect { snapshot -> _state.value = snapshot.toUiState() }
        }
    }

    private data class BaseSnapshot(
        val trips: List<Trip>,
        val vessels: List<Vessel>,
        val business: Business?,
        val profile: UserProfile?,
        val sync: SyncStatus = SyncStatus(),
        val localPending: Int = 0,
        val isOnline: Boolean = true,
    ) {
        fun toUiState(): HomeUiState {
            val names = vessels.associate { it.id to it.name }
            val items = trips.map { HomeTripItem(it, names[it.vesselId]) }
            val featured = items.firstOrNull { it.trip.status == TripStatus.ACTIVE }
                ?: items.firstOrNull { it.trip.status == TripStatus.DRAFT }
                ?: items.firstOrNull()
            val pending = maxOf(localPending, sync.pendingCount)
            return HomeUiState(
                fullName = profile?.fullName.orEmpty(),
                businessName = business?.name.orEmpty(),
                currencyCode = business?.currencyCode.orEmpty(),
                role = profile?.role,
                totalTrips = trips.size,
                draftTrips = trips.count { it.status == TripStatus.DRAFT },
                activeTrips = trips.count { it.status == TripStatus.ACTIVE },
                submittedTrips = trips.count { it.status == TripStatus.SUBMITTED },
                vesselCount = vessels.size,
                pendingCount = pending,
                conflictCount = sync.conflictTripIds.size,
                syncStatus = sync.copy(pendingCount = pending),
                isOnline = isOnline,
                recentTrips = items.take(3),
                featuredTrip = featured,
                isLoading = false,
            )
        }
    }

    companion object {
        fun factory(
            tripRepository: TripRepository,
            vesselRepository: VesselRepository,
            businessRepository: BusinessRepository,
            authRepository: AuthRepository,
            syncRepository: SyncRepository,
            pendingChangesRepository: PendingChangesRepository,
            connectivityMonitor: ConnectivityMonitor,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return HomeViewModel(
                    tripRepository,
                    vesselRepository,
                    businessRepository,
                    authRepository,
                    syncRepository,
                    pendingChangesRepository,
                    connectivityMonitor,
                ) as T
            }
        }
    }
}
