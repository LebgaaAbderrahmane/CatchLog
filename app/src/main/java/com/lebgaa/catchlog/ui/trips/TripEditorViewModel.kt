package com.lebgaa.catchlog.ui.trips

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripInput
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.validation.TripValidationResult
import com.lebgaa.catchlog.domain.validation.TripValidator
import com.lebgaa.catchlog.ui.common.FormParsers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class TripEditorUiState(
    val vesselOptions: List<Vessel> = emptyList(),
    val vesselId: String = "",
    val departureAtText: String = "",
    val returnAtText: String = "",
    val generalArea: String = "",
    val notes: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isEditing: Boolean = false,
    val reference: String = "",
    val status: com.lebgaa.catchlog.domain.model.TripStatus? = null,
    val captainName: String = "",
    @param:StringRes val errorRes: Int? = null,
)

sealed interface TripEditorEvent {
    data object Saved : TripEditorEvent
}

class TripEditorViewModel(
    private val tripRepository: TripRepository,
    private val vesselRepository: VesselRepository,
    private val tripId: String?,
    private val workScope: CoroutineScope? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val hasSavedDraft = listOf(
        KEY_VESSEL_ID,
        KEY_DEPARTURE,
        KEY_RETURN,
        KEY_AREA,
        KEY_NOTES,
    ).any { savedStateHandle.contains(it) }

    private val _state = MutableStateFlow(
        TripEditorUiState(
            vesselId = savedStateHandle[KEY_VESSEL_ID] ?: "",
            departureAtText = savedStateHandle[KEY_DEPARTURE] ?: "",
            returnAtText = savedStateHandle[KEY_RETURN] ?: "",
            generalArea = savedStateHandle[KEY_AREA] ?: "",
            notes = savedStateHandle[KEY_NOTES] ?: "",
            isLoading = true,
            isEditing = !tripId.isNullOrBlank(),
        ),
    )
    val state: StateFlow<TripEditorUiState> = _state

    private val _events = Channel<TripEditorEvent>(Channel.BUFFERED)
    val events: Flow<TripEditorEvent> = _events.receiveAsFlow()

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            val vessels = vesselRepository.observeVessels().first()
            if (tripId.isNullOrBlank()) {
                _state.value = _state.value.copy(vesselOptions = vessels, isLoading = false)
            } else {
                val trip = tripRepository.observeTrip(tripId).first()
                if (trip == null) {
                    _state.value = _state.value.copy(
                        vesselOptions = vessels,
                        isLoading = false,
                        errorRes = R.string.trip_not_found,
                    )
                } else if (hasSavedDraft) {
                    _state.value = _state.value.copy(
                        vesselOptions = vessels,
                        reference = trip.tripReference,
                        status = trip.status,
                        captainName = trip.captainNameSnapshot,
                        isLoading = false,
                    )
                } else {
                    _state.value = _state.value.copy(
                        vesselOptions = vessels,
                        vesselId = trip.vesselId,
                        departureAtText = FormParsers.formatUtcDateTime(trip.departureAt),
                        returnAtText = trip.returnAt?.let(FormParsers::formatUtcDateTime).orEmpty(),
                        generalArea = trip.generalArea.orEmpty(),
                        notes = trip.notes.orEmpty(),
                        reference = trip.tripReference,
                        status = trip.status,
                        captainName = trip.captainNameSnapshot,
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun onVesselSelected(vesselId: String) = updateField("vesselId") { it.copy(vesselId = vesselId) }

    fun onDepartureChanged(value: String) = updateField("departureAt") { it.copy(departureAtText = value) }

    fun onReturnChanged(value: String) = updateField("returnAt") { it.copy(returnAtText = value) }

    fun onGeneralAreaChanged(value: String) = updateField("generalArea") { it.copy(generalArea = value) }

    fun onNotesChanged(value: String) = updateField("notes") { it.copy(notes = value) }

    fun save() {
        val current = _state.value
        if (current.isSaving || current.isLoading) return
        val errors = mutableListOf<FieldError>()
        if (current.vesselId.isBlank()) errors += FieldError("vesselId", ValidationCode.REQUIRED)

        val departureText = current.departureAtText.trim()
        val departureAt = when {
            departureText.isEmpty() -> {
                errors += FieldError("departureAt", ValidationCode.REQUIRED)
                null
            }

            else -> FormParsers.parseUtcDateTimeMillis(departureText).also {
                if (it == null) errors += FieldError("departureAt", ValidationCode.INVALID_FORMAT)
                else if (it <= 0L) errors += FieldError("departureAt", ValidationCode.OUT_OF_RANGE)
            }
        }

        val returnText = current.returnAtText.trim()
        val returnAt = if (returnText.isEmpty()) {
            null
        } else {
            FormParsers.parseUtcDateTimeMillis(returnText).also {
                if (it == null) errors += FieldError("returnAt", ValidationCode.INVALID_FORMAT)
            }
        }

        var input: TripInput? = null
        if (errors.isEmpty() && departureAt != null) {
            if (returnAt != null && departureAt > 0L && returnAt < departureAt) {
                errors += FieldError("returnAt", ValidationCode.INVALID_DATE_RANGE)
            } else {
                val candidate = TripInput(
                    vesselId = current.vesselId,
                    departureAt = departureAt,
                    returnAt = returnAt,
                    generalArea = current.generalArea,
                    notes = current.notes,
                )
                when (val validation = TripValidator.validate(candidate)) {
                    is TripValidationResult.Invalid -> errors += validation.errors
                    is TripValidationResult.Valid -> input = validation.input
                }
            }
        }
        if (errors.isNotEmpty() || input == null) {
            _state.value = current.copy(
                errors = errors.associateBy { it.field },
                errorRes = null,
            )
            return
        }

        _state.value = current.copy(errors = emptyMap(), isSaving = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            val result = if (tripId.isNullOrBlank()) {
                tripRepository.createTrip(input)
            } else {
                tripRepository.updateTrip(tripId, input)
            }
            when (result) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isSaving = false)
                    _events.send(TripEditorEvent.Saved)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSaving = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        errorRes = when (result.error) {
                            is AppError.Validation -> null
                            is AppError.InvalidTripState -> R.string.trip_error_mutation
                            AppError.NotFound -> R.string.trip_not_found
                            AppError.NetworkRequired -> R.string.auth_error_network_required
                            AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
                            AppError.PermissionDenied -> R.string.auth_error_permission_denied
                            else -> R.string.auth_error_unexpected
                        },
                    )
                }
            }
        }
    }

    private fun updateField(field: String, transform: (TripEditorUiState) -> TripEditorUiState) {
        val current = _state.value
        if (current.isSaving || current.isLoading) return
        val updated = transform(current)
        if (updated == current) return
        val applied = updated.copy(errors = current.errors - field, errorRes = null)
        _state.value = applied
        persistDraft(applied)
    }

    private fun persistDraft(state: TripEditorUiState) {
        savedStateHandle[KEY_VESSEL_ID] = state.vesselId
        savedStateHandle[KEY_DEPARTURE] = state.departureAtText
        savedStateHandle[KEY_RETURN] = state.returnAtText
        savedStateHandle[KEY_AREA] = state.generalArea
        savedStateHandle[KEY_NOTES] = state.notes
    }

    companion object {
        private const val KEY_VESSEL_ID = "tripEditor.vesselId"
        private const val KEY_DEPARTURE = "tripEditor.departureAtText"
        private const val KEY_RETURN = "tripEditor.returnAtText"
        private const val KEY_AREA = "tripEditor.generalArea"
        private const val KEY_NOTES = "tripEditor.notes"

        fun factory(
            tripRepository: TripRepository,
            vesselRepository: VesselRepository,
            tripId: String?,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(TripEditorViewModel::class.java))
                return TripEditorViewModel(tripRepository, vesselRepository, tripId) as T
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras,
            ): T {
                require(modelClass.isAssignableFrom(TripEditorViewModel::class.java))
                return TripEditorViewModel(
                    tripRepository,
                    vesselRepository,
                    tripId,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
