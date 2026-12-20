package com.lebgaa.catchlog.ui.entries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.ui.common.DisplayFormat
import com.lebgaa.catchlog.ui.common.FormParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class EntryListItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val details: String? = null,
)

data class EntryListUiState(
    val items: List<EntryListItem> = emptyList(),
    val canEdit: Boolean = false,
    val isLoading: Boolean = true,
    val tripAvailable: Boolean = true,
)

class EntryListViewModel(
    private val tripEntryRepository: TripEntryRepository,
    private val tripRepository: TripRepository,
    private val businessRepository: BusinessRepository,
    private val membershipProvider: MembershipProvider,
    private val tripId: String,
    private val type: EntryType,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(EntryListUiState())
    val state: StateFlow<EntryListUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            combine(
                tripEntryRepository.observeEntries(tripId),
                tripRepository.observeTrip(tripId),
                membershipProvider.observeMembership(),
                businessRepository.observeBusiness(),
            ) { entries, trip, membership, business ->
                val isAssignedCaptain = membership != null &&
                    membership.role == UserRole.CAPTAIN &&
                    trip != null &&
                    trip.businessId == membership.businessId &&
                    trip.captainId == membership.userId &&
                    trip.deletedAt == null
                val editable = isAssignedCaptain &&
                    (trip?.status == TripStatus.DRAFT || trip?.status == TripStatus.ACTIVE)
                val items = when (type) {
                    EntryType.CATCH -> entries.catches.map { entry ->
                        val weight = DisplayFormat.formatWeightKilograms(entry.weightGrams)
                        val grade = entry.qualityGrade?.takeIf { it.isNotBlank() }
                        EntryListItem(
                            id = entry.id,
                            title = entry.species,
                            subtitle = if (grade != null) "$weight · $grade" else weight,
                            details = entry.notes,
                        )
                    }

                    EntryType.EXPENSE -> entries.expenses.map { entry ->
                        EntryListItem(
                            id = entry.id,
                            title = "${entry.category.name} · " +
                                DisplayFormat.formatMoneyMinor(
                                    entry.amountMinor,
                                    business?.currencyCode.orEmpty(),
                                ),
                            subtitle = FormParsers.formatUtcDateTime(entry.incurredAt),
                            details = entry.note,
                        )
                    }

                    EntryType.SALE -> entries.sales.map { entry ->
                        EntryListItem(
                            id = entry.id,
                            title = "${entry.species} · " + DisplayFormat.formatMoneyMinor(
                                entry.totalAmountMinor,
                                business?.currencyCode.orEmpty(),
                            ),
                            subtitle = DisplayFormat.formatWeightKilograms(entry.weightGrams) +
                                " · " + FormParsers.formatUtcDateTime(entry.soldAt),
                            details = entry.buyerName,
                        )
                    }
                }
                EntryListUiState(
                    items = items,
                    canEdit = editable,
                    isLoading = false,
                    tripAvailable = trip != null,
                )
            }.collect { _state.value = it }
        }
    }

    companion object {
        fun factory(
            tripEntryRepository: TripEntryRepository,
            tripRepository: TripRepository,
            businessRepository: BusinessRepository,
            membershipProvider: MembershipProvider,
            tripId: String,
            type: EntryType,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(EntryListViewModel::class.java))
                return EntryListViewModel(
                    tripEntryRepository,
                    tripRepository,
                    businessRepository,
                    membershipProvider,
                    tripId,
                    type,
                ) as T
            }
        }
    }
}
