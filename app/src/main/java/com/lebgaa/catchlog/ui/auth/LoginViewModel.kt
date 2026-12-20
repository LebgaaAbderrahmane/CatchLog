package com.lebgaa.catchlog.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.validation.AuthValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isSubmitting: Boolean = false,
    val screenErrorRes: Int? = null,
)

class LoginViewModel(
    private val authRepository: AuthRepository,
    private val workScope: CoroutineScope? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    // Only non-secret account email is persisted across process recreation.
    private val _state = MutableStateFlow(
        LoginUiState(email = savedStateHandle[KEY_EMAIL] ?: ""),
    )
    val state: StateFlow<LoginUiState> = _state

    fun onEmailChanged(value: String) {
        val current = _state.value
        if (current.isSubmitting) return
        _state.value = current.copy(
            email = value,
            errors = current.errors - "email",
            screenErrorRes = null,
        )
        savedStateHandle[KEY_EMAIL] = value
    }

    fun onPasswordChanged(value: String) {
        val current = _state.value
        if (current.isSubmitting) return
        _state.value = current.copy(
            password = value,
            errors = current.errors - "password",
            screenErrorRes = null,
        )
    }

    fun submit() {
        val current = _state.value
        if (current.isSubmitting) return
        val validationErrors = AuthValidator.validateLogin(current.email.trim(), current.password)
        if (validationErrors.isNotEmpty()) {
            _state.value = current.copy(
                errors = validationErrors.associateBy { it.field },
                screenErrorRes = null,
            )
            return
        }
        _state.value = current.copy(
            errors = emptyMap(),
            isSubmitting = true,
            screenErrorRes = null,
        )
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = authRepository.login(current.email.trim(), current.password)) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isSubmitting = false)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSubmitting = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        screenErrorRes = result.error.screenMessageRes(),
                    )
                }
            }
        }
    }

    companion object {
        private const val KEY_EMAIL = "login.email"

        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(LoginViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return LoginViewModel(authRepository) as T
                }

                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T {
                    require(modelClass.isAssignableFrom(LoginViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return LoginViewModel(
                        authRepository,
                        savedStateHandle = extras.createSavedStateHandle(),
                    ) as T
                }
            }
    }
}
