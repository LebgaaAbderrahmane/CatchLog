package com.lebgaa.catchlog.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.validation.AuthValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class SignupMode { OWNER, CAPTAIN }

data class SignupUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val businessName: String = "",
    val currencyCode: String = "",
    val inviteCode: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isSubmitting: Boolean = false,
    val screenErrorRes: Int? = null,
    val awaitingConfirmationForEmail: String? = null,
)

class SignupViewModel(
    private val authRepository: AuthRepository,
    val mode: SignupMode,
    private val workScope: CoroutineScope? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    // Restore ordinary registration inputs only; passwords are never saved.
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(
        SignupUiState(
            fullName = savedStateHandle[KEY_FULL_NAME] ?: "",
            email = savedStateHandle[KEY_EMAIL] ?: "",
            businessName = savedStateHandle[KEY_BUSINESS_NAME] ?: "",
            currencyCode = savedStateHandle[KEY_CURRENCY] ?: "",
            inviteCode = savedStateHandle[KEY_INVITE_CODE] ?: "",
        ),
    )
    val state: kotlinx.coroutines.flow.StateFlow<SignupUiState> = _state

    fun onFullNameChanged(value: String) = update("fullName") { it.copy(fullName = value) }

    fun onEmailChanged(value: String) = update("email") { it.copy(email = value) }

    fun onPasswordChanged(value: String) = update("password") { it.copy(password = value) }

    fun onBusinessNameChanged(value: String) = update("businessName") { it.copy(businessName = value) }

    fun onCurrencyChanged(value: String) = update("currencyCode") {
        it.copy(currencyCode = value.uppercase())
    }

    fun onInviteCodeChanged(value: String) = update("inviteCode") { it.copy(inviteCode = value) }

    fun submit() {
        val current = _state.value
        if (current.isSubmitting) return

        val validationErrors = when (mode) {
            SignupMode.OWNER -> AuthValidator.validateOwnerRegistration(
                com.lebgaa.catchlog.domain.model.OwnerRegistrationInput(
                    fullName = current.fullName,
                    email = current.email,
                    password = current.password,
                    businessName = current.businessName,
                    currencyCode = current.currencyCode,
                ),
            )

            SignupMode.CAPTAIN -> AuthValidator.validateCaptainRegistration(
                com.lebgaa.catchlog.domain.model.CaptainRegistrationInput(
                    fullName = current.fullName,
                    email = current.email,
                    password = current.password,
                    inviteCode = current.inviteCode,
                ),
            )
        }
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
            val result = when (mode) {
                SignupMode.OWNER -> authRepository.registerOwner(
                    com.lebgaa.catchlog.domain.model.OwnerRegistrationInput(
                        fullName = current.fullName.trim(),
                        email = current.email.trim(),
                        password = current.password,
                        businessName = current.businessName.trim(),
                        currencyCode = current.currencyCode.trim().uppercase(),
                    ),
                )

                SignupMode.CAPTAIN -> authRepository.registerCaptain(
                    com.lebgaa.catchlog.domain.model.CaptainRegistrationInput(
                        fullName = current.fullName.trim(),
                        email = current.email.trim(),
                        password = current.password,
                        inviteCode = current.inviteCode.trim().uppercase(),
                    ),
                )
            }
            when (result) {
                is AppResult.Success -> {
                    val session = authRepository.observeSession().first()
                    if (session is SessionState.Unauthenticated) {
                        _state.value = _state.value.copy(
                            isSubmitting = false,
                            awaitingConfirmationForEmail = current.email.trim(),
                        )
                    } else {
                        _state.value = _state.value.copy(isSubmitting = false)
                    }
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

    fun clearConfirmation() {
        _state.value = _state.value.copy(awaitingConfirmationForEmail = null)
    }

    private fun update(field: String, transform: (SignupUiState) -> SignupUiState) {
        val current = _state.value
        if (current.isSubmitting || current.awaitingConfirmationForEmail != null) return
        val updated = transform(current)
        if (updated == current) return
        val applied = updated.copy(
            errors = current.errors - field,
            screenErrorRes = null,
        )
        _state.value = applied
        persistDraft(applied)
    }

    private fun persistDraft(state: SignupUiState) {
        savedStateHandle[KEY_FULL_NAME] = state.fullName
        savedStateHandle[KEY_EMAIL] = state.email
        savedStateHandle[KEY_BUSINESS_NAME] = state.businessName
        savedStateHandle[KEY_CURRENCY] = state.currencyCode
        savedStateHandle[KEY_INVITE_CODE] = state.inviteCode
    }

    companion object {
        private const val KEY_FULL_NAME = "signup.fullName"
        private const val KEY_EMAIL = "signup.email"
        private const val KEY_BUSINESS_NAME = "signup.businessName"
        private const val KEY_CURRENCY = "signup.currencyCode"
        private const val KEY_INVITE_CODE = "signup.inviteCode"

        fun factory(
            authRepository: AuthRepository,
            mode: SignupMode,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(SignupViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return SignupViewModel(authRepository, mode) as T
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras,
            ): T {
                require(modelClass.isAssignableFrom(SignupViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return SignupViewModel(
                    authRepository,
                    mode,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
