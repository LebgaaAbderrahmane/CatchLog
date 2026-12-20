package com.lebgaa.catchlog.ui.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import com.lebgaa.catchlog.domain.validation.AuthValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isUpdating: Boolean = false,
    @param:StringRes val messageRes: Int? = null,
    @param:StringRes val errorRes: Int? = null,
)

class ChangePasswordViewModel(
    private val authRepository: AuthRepository,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(ChangePasswordUiState())
    val state: StateFlow<ChangePasswordUiState> = _state

    fun onCurrentPasswordChanged(value: String) = updateField("currentPassword") {
        it.copy(currentPassword = value)
    }

    fun onNewPasswordChanged(value: String) = updateField("newPassword") {
        it.copy(newPassword = value)
    }

    fun onConfirmPasswordChanged(value: String) = updateField("confirmPassword") {
        it.copy(confirmPassword = value)
    }

    fun submit() {
        val current = _state.value
        if (current.isUpdating) return
        val errors = validate(current).toMutableList()
        if (errors.isNotEmpty()) {
            _state.value = current.copy(
                errors = errors.associateBy { it.field },
                messageRes = null,
                errorRes = null,
            )
            return
        }
        _state.value = current.copy(
            errors = emptyMap(),
            isUpdating = true,
            messageRes = null,
            errorRes = null,
        )
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = authRepository.changePassword(current.currentPassword, current.newPassword)) {
                is AppResult.Success -> {
                    _state.value = ChangePasswordUiState(
                        isUpdating = false,
                        messageRes = R.string.profile_password_changed,
                    )
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isUpdating = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        messageRes = null,
                        errorRes = passwordErrorRes(result.error),
                    )
                }
            }
        }
    }

    private fun validate(state: ChangePasswordUiState): List<FieldError> {
        val errors = AuthValidator.validatePasswordChange(
            currentPassword = state.currentPassword,
            newPassword = state.newPassword,
        ).toMutableList()
        when {
            state.confirmPassword.isEmpty() -> errors += FieldError("confirmPassword", ValidationCode.REQUIRED)
            state.confirmPassword != state.newPassword ->
                errors += FieldError("confirmPassword", ValidationCode.INVALID_FORMAT)
        }
        return errors
    }

    @StringRes
    private fun passwordErrorRes(error: AppError): Int = when (error) {
        AppError.InvalidCredentials -> R.string.profile_current_password_incorrect
        AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
        AppError.NetworkRequired -> R.string.auth_error_network_required
        AppError.PermissionDenied -> R.string.auth_error_permission_denied
        else -> R.string.auth_error_unexpected
    }

    private fun updateField(field: String, transform: (ChangePasswordUiState) -> ChangePasswordUiState) {
        val current = _state.value
        if (current.isUpdating) return
        val updated = transform(current)
        if (updated == current) return
        _state.value = updated.copy(
            errors = current.errors - field,
            messageRes = null,
            errorRes = null,
        )
    }

    companion object {
        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(ChangePasswordViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return ChangePasswordViewModel(authRepository) as T
                }
            }
    }
}
