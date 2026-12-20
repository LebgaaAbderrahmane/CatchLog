package com.lebgaa.catchlog.ui.trips

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripQuery
import com.lebgaa.catchlog.domain.model.TripSort
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.ui.common.FormParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class TripListItem(
    val trip: Trip,
    val vesselName: String?,
)

data class TripFilterControls(
    val search: String = "",
    val status: TripStatus? = null,
    val departureFromText: String = "",
    val departureToText: String = "",
    val vesselId: String? = null,
    val sort: TripSort = TripSort.DEPARTURE_NEWEST,
) {
    val isFiltered: Boolean
        get() = search.isNotBlank() ||
            status != null ||
            departureFromText.isNotBlank() ||
            departureToText.isNotBlank() ||
            vesselId != null

    val hasActiveControls: Boolean
        get() = isFiltered || sort != TripSort.DEPARTURE_NEWEST
}

data class TripListUiState(
    val items: List<TripListItem> = emptyList(),
    val role: UserRole? = null,
    val isLoading: Boolean = true,
    val search: String = "",
    val status: TripStatus? = null,
    val departureFromText: String = "",
    val departureToText: String = "",
    val vesselId: String? = null,
    val sort: TripSort = TripSort.DEPARTURE_NEWEST,
    val vesselOptions: List<Vessel> = emptyList(),
    val errors: Map<String, FieldError> = emptyMap(),
    val isFiltered: Boolean = false,
    val hasActiveControls: Boolean = false,
    val isEmpty: Boolean = false,
    val hasNoResults: Boolean = false,
) {
    val resultCount: Int get() = items.size
}

@OptIn(ExperimentalCoroutinesApi::class)
class TripListViewModel(
    tripRepository: TripRepository,
    vesselRepository: VesselRepository,
    membershipProvider: MembershipProvider,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _controls = MutableStateFlow(TripFilterControls())
    val controls: StateFlow<TripFilterControls> = _controls

    private val _state = MutableStateFlow(TripListUiState())
    val state: StateFlow<TripListUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        val results = _controls
            .map(::toQuery)
            .distinctUntilChanged()
            .flatMapLatest { tripRepository.observeTrips(it) }

        scope.launch {
            combine(
                _controls,
                results,
                vesselRepository.observeVessels(),
                membershipProvider.observeMembership(),
            ) { controls, trips, vessels, membership ->
                val names = vessels.associate { it.id to it.name }
                val errors = validateDateControls(controls)
                val items = trips.map { TripListItem(it, names[it.vesselId]) }
                TripListUiState(
                    items = items,
                    role = membership?.role,
                    isLoading = false,
                    search = controls.search,
                    status = controls.status,
                    departureFromText = controls.departureFromText,
                    departureToText = controls.departureToText,
                    vesselId = controls.vesselId,
                    sort = controls.sort,
                    vesselOptions = vessels,
                    errors = errors,
                    isFiltered = controls.isFiltered,
                    hasActiveControls = controls.hasActiveControls,
                    isEmpty = items.isEmpty() && !controls.isFiltered,
                    hasNoResults = items.isEmpty() && controls.isFiltered,
                )
            }.collect { _state.value = it }
        }
    }

    fun onSearchChanged(value: String) {
        _controls.value = _controls.value.copy(search = value)
    }

    fun onStatusSelected(status: TripStatus?) {
        _controls.value = _controls.value.copy(status = status)
    }

    fun onSortSelected(sort: TripSort) {
        _controls.value = _controls.value.copy(sort = sort)
    }

    fun onDepartureFromChanged(value: String) {
        _controls.value = _controls.value.copy(departureFromText = value)
    }

    fun onDepartureToChanged(value: String) {
        _controls.value = _controls.value.copy(departureToText = value)
    }

    fun onVesselSelected(vesselId: String?) {
        _controls.value = _controls.value.copy(vesselId = vesselId)
    }

    fun clearFilters() {
        _controls.value = TripFilterControls()
    }

    private fun toQuery(controls: TripFilterControls): TripQuery {
        val from = controls.departureFromText.trim().takeIf { it.isNotEmpty() }
            ?.let(FormParsers::parseUtcDateMillis)
        val toDate = controls.departureToText.trim().takeIf { it.isNotEmpty() }
            ?.let(FormParsers::parseUtcDateMillis)
        return TripQuery(
            search = controls.search.trim(),
            status = controls.status,
            departureFrom = from,
            departureTo = toDate?.let { it + DAY_MILLIS - 1 },
            vesselId = controls.vesselId,
            sort = controls.sort,
        )
    }

    private fun validateDateControls(controls: TripFilterControls): Map<String, FieldError> {
        val errors = mutableMapOf<String, FieldError>()
        val from = controls.departureFromText.trim()
        if (from.isNotEmpty() && FormParsers.parseUtcDateMillis(from) == null) {
            errors["departureFrom"] = FieldError("departureFrom", ValidationCode.INVALID_FORMAT)
        }
        val to = controls.departureToText.trim()
        if (to.isNotEmpty() && FormParsers.parseUtcDateMillis(to) == null) {
            errors["departureTo"] = FieldError("departureTo", ValidationCode.INVALID_FORMAT)
        }
        val fromMillis = from.takeIf { it.isNotEmpty() }?.let(FormParsers::parseUtcDateMillis)
        val toMillis = to.takeIf { it.isNotEmpty() }?.let(FormParsers::parseUtcDateMillis)
        if (fromMillis != null && toMillis != null && fromMillis > toMillis) {
            errors["departureTo"] = FieldError("departureTo", ValidationCode.INVALID_DATE_RANGE)
        }
        return errors
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L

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
