package com.lebgaa.catchlog.ui.patterns

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.domain.result.FieldError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SampleFormUiState(
    val name: String = "",
    val quantity: String = "",
    val date: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isSubmitting: Boolean = false,
    val hasSubmitError: Boolean = false,
)

sealed interface SampleFormEvent {
    data object Submitted : SampleFormEvent
}

class SampleFormViewModel(
    private val submitOperation: suspend () -> Unit,
    private val workScope: CoroutineScope?,
) : ViewModel() {

    constructor() : this(
        submitOperation = { delay(600) },
        workScope = null,
    )

    private val _state = MutableStateFlow(SampleFormUiState())
    val state: StateFlow<SampleFormUiState> = _state.asStateFlow()

    private val _events = Channel<SampleFormEvent>(Channel.BUFFERED)
    val events: Flow<SampleFormEvent> = _events.receiveAsFlow()

    fun onNameChanged(value: String) = updateField("name") { copy(name = value) }

    fun onQuantityChanged(value: String) = updateField("quantity") { copy(quantity = value) }

    fun onDateChanged(value: String) = updateField("date") { copy(date = value) }

    fun submit() {
        val current = _state.value
        if (current.isSubmitting) return

        val fieldErrors = SampleFormValidator.validate(
            name = current.name,
            quantity = current.quantity,
            date = current.date,
        )
        if (fieldErrors.isNotEmpty()) {
            _state.value = current.copy(
                errors = fieldErrors.associateBy { it.field },
                hasSubmitError = false,
            )
            return
        }

        _state.value = current.copy(
            errors = emptyMap(),
            isSubmitting = true,
            hasSubmitError = false,
        )

        val scope = workScope ?: viewModelScope
        scope.launch {
            try {
                submitOperation()
                _state.update { it.copy(isSubmitting = false, hasSubmitError = false) }
                _events.send(SampleFormEvent.Submitted)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _state.update { it.copy(isSubmitting = false, hasSubmitError = true) }
            }
        }
    }

    private fun updateField(field: String, transform: SampleFormUiState.() -> SampleFormUiState) {
        _state.update { current ->
            if (current.isSubmitting) {
                current
            } else {
                val updated = current.transform()
                if (updated == current) {
                    current
                } else {
                    updated.copy(
                        errors = current.errors - field,
                        hasSubmitError = false,
                    )
                }
            }
        }
    }
}
