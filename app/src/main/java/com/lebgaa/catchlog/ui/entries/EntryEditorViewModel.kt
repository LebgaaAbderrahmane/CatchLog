package com.lebgaa.catchlog.ui.entries

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.CatchInput
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.validation.CatchValidationResult
import com.lebgaa.catchlog.domain.validation.EntryValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class EntryEditorUiState(
    val species: String = "",
    val weightText: String = "",
    val qualityGrade: String = "",
    val notes: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val isReadOnly: Boolean = true,
    val isEditing: Boolean = false,
    @param:StringRes val errorRes: Int? = null,
)

sealed interface EntryEditorEvent {
    data object Saved : EntryEditorEvent
    data object Deleted : EntryEditorEvent
}

class EntryEditorViewModel(
    private val tripEntryRepository: TripEntryRepository,
    private val tripRepository: TripRepository,
    private val membershipProvider: MembershipProvider,
    private val tripId: String,
    private val type: EntryType,
    private val entryId: String?,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(
        EntryEditorUiState(isEditing = !entryId.isNullOrBlank()),
    )
    val state: StateFlow<EntryEditorUiState> = _state

    private val _events = Channel<EntryEditorEvent>(Channel.BUFFERED)
    val events: Flow<EntryEditorEvent> = _events.receiveAsFlow()

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            if (type != EntryType.CATCH) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorRes = R.string.auth_error_unexpected,
                )
                return@launch
            }
            val trip = tripRepository.observeTrip(tripId).first()
            val membership = membershipProvider.currentMembership()
            val canMutate = trip != null &&
                membership != null &&
                membership.role == UserRole.CAPTAIN &&
                trip.businessId == membership.businessId &&
                trip.captainId == membership.userId &&
                trip.deletedAt == null &&
                (trip.status == TripStatus.DRAFT || trip.status == TripStatus.ACTIVE)
            if (trip == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorRes = R.string.entry_not_found,
                )
                return@launch
            }
            if (entryId.isNullOrBlank()) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isReadOnly = !canMutate,
                    errorRes = if (canMutate) null else R.string.entry_read_only,
                )
                return@launch
            }
            val entries = tripEntryRepository.observeEntries(tripId).first()
            val existing = entries.catches.firstOrNull { it.id == entryId }
            if (existing == null) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorRes = R.string.entry_not_found,
                )
                return@launch
            }
            _state.value = _state.value.copy(
                species = existing.species,
                weightText = existing.weightGrams.toString(),
                qualityGrade = existing.qualityGrade.orEmpty(),
                notes = existing.notes.orEmpty(),
                isLoading = false,
                isReadOnly = !canMutate,
            )
        }
    }

    fun onSpeciesChanged(value: String) = updateField("species") { it.copy(species = value) }

    fun onWeightChanged(value: String) = updateField("weightGrams") { it.copy(weightText = value) }

    fun onQualityChanged(value: String) = updateField("qualityGrade") { it.copy(qualityGrade = value) }

    fun onNotesChanged(value: String) = updateField("notes") { it.copy(notes = value) }

    fun save() {
        val current = _state.value
        if (current.isSaving || current.isDeleting || current.isLoading || current.isReadOnly) return
        if (type != EntryType.CATCH) return
        val errors = mutableListOf<FieldError>()
        val species = current.species.trim()
        if (species.isEmpty()) errors += FieldError("species", ValidationCode.REQUIRED)

        val weightRaw = current.weightText.trim()
        val weightGrams: Long? = when {
            weightRaw.isEmpty() -> {
                errors += FieldError("weightGrams", ValidationCode.REQUIRED)
                null
            }

            !Regex("^-?\\d+$").matches(weightRaw) -> {
                errors += FieldError("weightGrams", ValidationCode.INVALID_FORMAT)
                null
            }

            weightRaw.toLongOrNull() == null -> {
                errors += FieldError("weightGrams", ValidationCode.OUT_OF_RANGE)
                null
            }

            weightRaw.toLong() <= 0L -> {
                errors += FieldError("weightGrams", ValidationCode.OUT_OF_RANGE)
                null
            }

            else -> weightRaw.toLong()
        }

        val input = if (errors.isEmpty() && weightGrams != null) {
            when (
                val validation = EntryValidator.validateCatch(
                    CatchInput(
                        species = species,
                        weightGrams = weightGrams,
                        qualityGrade = current.qualityGrade,
                        notes = current.notes,
                    ),
                )
            ) {
                is CatchValidationResult.Invalid -> {
                    errors += validation.errors
                    null
                }

                is CatchValidationResult.Valid -> validation.input
            }
        } else {
            null
        }
        if (errors.isNotEmpty() || input == null) {
            _state.value = current.copy(errors = errors.associateBy { it.field }, errorRes = null)
            return
        }

        _state.value = current.copy(errors = emptyMap(), isSaving = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            val result = if (entryId.isNullOrBlank()) {
                tripEntryRepository.addCatch(tripId, input)
            } else {
                tripEntryRepository.updateCatch(entryId, input)
            }
            when (result) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isSaving = false)
                    _events.send(EntryEditorEvent.Saved)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSaving = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        errorRes = failureRes(result.error),
                    )
                }
            }
        }
    }

    fun deleteEntry() {
        val current = _state.value
        if (entryId.isNullOrBlank() || current.isDeleting || current.isSaving || current.isReadOnly) return
        if (type != EntryType.CATCH) return
        _state.value = current.copy(isDeleting = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = tripEntryRepository.deleteCatch(entryId)) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isDeleting = false)
                    _events.send(EntryEditorEvent.Deleted)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isDeleting = false,
                        errorRes = failureRes(result.error),
                    )
                }
            }
        }
    }

    private fun failureRes(error: AppError): Int = when (error) {
        is AppError.Validation -> null
        is AppError.InvalidTripState -> R.string.common_error_invalid_trip_state
        AppError.NotFound -> R.string.entry_not_found
        AppError.PermissionDenied -> R.string.auth_error_permission_denied
        AppError.NetworkRequired -> R.string.auth_error_network_required
        AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
        else -> R.string.auth_error_unexpected
    }.let { it ?: R.string.auth_error_unexpected }

    private fun updateField(field: String, transform: (EntryEditorUiState) -> EntryEditorUiState) {
        val current = _state.value
        if (current.isSaving || current.isDeleting || current.isLoading || current.isReadOnly) return
        val updated = transform(current)
        if (updated == current) return
        _state.value = updated.copy(errors = current.errors - field, errorRes = null)
    }

    companion object {
        fun factory(
            tripEntryRepository: TripEntryRepository,
            tripRepository: TripRepository,
            membershipProvider: MembershipProvider,
            tripId: String,
            type: EntryType,
            entryId: String?,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(EntryEditorViewModel::class.java))
                return EntryEditorViewModel(
                    tripEntryRepository,
                    tripRepository,
                    membershipProvider,
                    tripId,
                    type,
                    entryId,
                ) as T
            }
        }
    }
}
