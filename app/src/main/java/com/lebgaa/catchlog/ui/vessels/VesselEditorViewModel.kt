package com.lebgaa.catchlog.ui.vessels

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.VesselInput
import com.lebgaa.catchlog.domain.repository.VesselRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.validation.VesselValidationResult
import com.lebgaa.catchlog.domain.validation.VesselValidator
import com.lebgaa.catchlog.ui.auth.screenMessageRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class VesselEditorUiState(
    val name: String = "",
    val registrationNumber: String = "",
    val notes: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @param:StringRes val errorRes: Int? = null,
    val isEditing: Boolean = false,
)

sealed interface VesselEditorEvent {
    data object Saved : VesselEditorEvent
}

class VesselEditorViewModel(
    private val vesselRepository: VesselRepository,
    private val vesselId: String?,
    private val workScope: CoroutineScope? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val hasSavedDraft = listOf(KEY_NAME, KEY_REGISTRATION, KEY_NOTES)
        .any { savedStateHandle.contains(it) }

    private val _state = MutableStateFlow(
        VesselEditorUiState(
            name = savedStateHandle[KEY_NAME] ?: "",
            registrationNumber = savedStateHandle[KEY_REGISTRATION] ?: "",
            notes = savedStateHandle[KEY_NOTES] ?: "",
            isLoading = !vesselId.isNullOrBlank(),
            isEditing = !vesselId.isNullOrBlank(),
        ),
    )
    val state: StateFlow<VesselEditorUiState> = _state

    private val _events = Channel<VesselEditorEvent>(Channel.BUFFERED)
    val events: Flow<VesselEditorEvent> = _events.receiveAsFlow()

    init {
        if (!vesselId.isNullOrBlank()) {
            val scope = workScope ?: viewModelScope
            scope.launch {
                val vessel = vesselRepository.observeVessel(vesselId).first()
                _state.value = when {
                    vessel == null -> _state.value.copy(
                        isLoading = false,
                        errorRes = R.string.vessel_error_not_found,
                    )

                    hasSavedDraft -> _state.value.copy(isLoading = false)

                    else -> _state.value.copy(
                        name = vessel.name,
                        registrationNumber = vessel.registrationNumber.orEmpty(),
                        notes = vessel.notes.orEmpty(),
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun onNameChanged(value: String) = updateField("name") { it.copy(name = value) }

    fun onRegistrationChanged(value: String) = updateField("registrationNumber") {
        it.copy(registrationNumber = value)
    }

    fun onNotesChanged(value: String) = updateField("notes") { it.copy(notes = value) }

    fun save() {
        val current = _state.value
        if (current.isSaving || current.isLoading) return
        val input = VesselInput(
            name = current.name,
            registrationNumber = current.registrationNumber,
            notes = current.notes,
        )
        when (val validation = VesselValidator.validate(input)) {
            is VesselValidationResult.Invalid -> {
                _state.value = current.copy(errors = validation.errors.associateBy { it.field }, errorRes = null)
                return
            }

            is VesselValidationResult.Valid -> Unit
        }
        _state.value = current.copy(errors = emptyMap(), isSaving = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            val result = if (vesselId.isNullOrBlank()) {
                vesselRepository.createVessel(input)
            } else {
                vesselRepository.updateVessel(vesselId, input)
            }
            when (result) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isSaving = false)
                    _events.send(VesselEditorEvent.Saved)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSaving = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        errorRes = result.error.screenMessageRes() ?: R.string.auth_error_unexpected,
                    )
                }
            }
        }
    }

    private fun updateField(field: String, transform: (VesselEditorUiState) -> VesselEditorUiState) {
        val current = _state.value
        if (current.isSaving || current.isLoading) return
        val updated = transform(current)
        if (updated == current) return
        val applied = updated.copy(errors = current.errors - field, errorRes = null)
        _state.value = applied
        persistDraft(applied)
    }

    private fun persistDraft(state: VesselEditorUiState) {
        savedStateHandle[KEY_NAME] = state.name
        savedStateHandle[KEY_REGISTRATION] = state.registrationNumber
        savedStateHandle[KEY_NOTES] = state.notes
    }

    companion object {
        private const val KEY_NAME = "vesselEditor.name"
        private const val KEY_REGISTRATION = "vesselEditor.registrationNumber"
        private const val KEY_NOTES = "vesselEditor.notes"

        fun factory(vesselRepository: VesselRepository, vesselId: String?): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(VesselEditorViewModel::class.java))
                    return VesselEditorViewModel(vesselRepository, vesselId) as T
                }

                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T {
                    require(modelClass.isAssignableFrom(VesselEditorViewModel::class.java))
                    return VesselEditorViewModel(
                        vesselRepository,
                        vesselId,
                        savedStateHandle = extras.createSavedStateHandle(),
                    ) as T
                }
            }
    }
}
