package com.lebgaa.catchlog.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.sync.ConnectivityMonitor
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripFinancialSummary
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.flowOf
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
    val totalRevenueMinor: Long = 0L,
    val totalOperatingCostMinor: Long = 0L,
    val totalEstimatedResultMinor: Long = 0L,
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

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val tripRepository: TripRepository,
    private val vesselRepository: VesselRepository,
    private val businessRepository: BusinessRepository,
    private val reportRepository: ReportRepository,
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
        val tripsFlow = tripRepository
            .observeTrips(TripQuery(sort = TripSort.RECENTLY_UPDATED))
            .distinctUntilChanged()
            .shareIn(scope, SharingStarted.Eagerly, replay = 1)
        val profileFlow = authRepository
            .observeProfile()
            .distinctUntilChanged()
            .shareIn(scope, SharingStarted.Eagerly, replay = 1)
        val baseFlow = combine(
            tripsFlow,
            vesselRepository.observeVessels(),
            businessRepository.observeBusiness(),
            profileFlow,
        ) { trips, vessels, business, profile ->
            BaseSnapshot(trips, vessels, business, profile)
        }
        // Only Owners view the money summary card; Captains avoid extra summary queries.
        val moneyFlow = combine(tripsFlow, profileFlow) { trips, profile ->
            trips to profile
        }.flatMapLatest { (trips, profile) ->
            if (trips.isEmpty() || profile?.role != UserRole.OWNER) {
                flowOf(emptyList())
            } else {
                combine(trips.map { reportRepository.observeTripSummary(it.id) }) { summaries ->
                    summaries.toList()
                }
            }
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
                .combine(moneyFlow) { base, summaries ->
                    base.copy(summaries = summaries)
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
        val summaries: List<TripFinancialSummary> = emptyList(),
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
                totalRevenueMinor = summaries.sumOf { it.totalRevenueMinor },
                totalOperatingCostMinor = summaries.sumOf { it.totalOperatingCostMinor },
                totalEstimatedResultMinor = summaries.sumOf { it.estimatedResultMinor },
                isLoading = false,
            )
        }
    }

    companion object {
        fun factory(
            tripRepository: TripRepository,
            vesselRepository: VesselRepository,
            businessRepository: BusinessRepository,
            reportRepository: ReportRepository,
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
                    reportRepository,
                    authRepository,
                    syncRepository,
                    pendingChangesRepository,
                    connectivityMonitor,
                ) as T
            }
        }
    }
}
