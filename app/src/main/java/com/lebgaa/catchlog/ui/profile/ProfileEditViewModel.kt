package com.lebgaa.catchlog.ui.profile

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.ProfileUpdateInput
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.validation.AuthValidator
import com.lebgaa.catchlog.ui.auth.screenMessageRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ProfileEditUiState(
    val fullName: String = "",
    val phone: String = "",
    val errors: Map<String, FieldError> = emptyMap(),
    val isSaving: Boolean = false,
    @param:StringRes val messageRes: Int? = null,
    @param:StringRes val errorRes: Int? = null,
)

class ProfileEditViewModel(
    private val authRepository: AuthRepository,
    private val workScope: CoroutineScope? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val hasSavedDraft = savedStateHandle.contains(KEY_FULL_NAME) ||
        savedStateHandle.contains(KEY_PHONE)

    private val _state = MutableStateFlow(
        ProfileEditUiState(
            fullName = savedStateHandle[KEY_FULL_NAME] ?: "",
            phone = savedStateHandle[KEY_PHONE] ?: "",
        ),
    )
    val state: StateFlow<ProfileEditUiState> = _state

    private var initialized = hasSavedDraft

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            authRepository.observeProfile().collect { profile ->
                if (!initialized && profile != null) {
                    initialized = true
                    _state.value = _state.value.copy(
                        fullName = profile.fullName,
                        phone = profile.phone.orEmpty(),
                    )
                }
            }
        }
    }

    fun onFullNameChanged(value: String) = updateField("fullName") {
        it.copy(fullName = value)
    }

    fun onPhoneChanged(value: String) = updateField("phone") {
        it.copy(phone = value)
    }

    fun save() {
        val current = _state.value
        if (current.isSaving) return
        val input = ProfileUpdateInput(
            fullName = current.fullName.trim(),
            phone = current.phone.trim().takeIf { it.isNotEmpty() },
        )
        val errors = AuthValidator.validateProfileUpdate(input)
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
            isSaving = true,
            messageRes = null,
            errorRes = null,
        )
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = authRepository.updateProfile(input)) {
                is AppResult.Success -> {
                    val saved = _state.value.copy(
                        fullName = result.value.fullName,
                        phone = result.value.phone.orEmpty(),
                        errors = emptyMap(),
                        isSaving = false,
                        messageRes = R.string.profile_saved,
                        errorRes = null,
                    )
                    _state.value = saved
                    persistDraft(saved)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isSaving = false,
                        errors = (result.error as? AppError.Validation)
                            ?.fieldErrors?.associateBy { it.field }
                            .orEmpty(),
                        messageRes = null,
                        errorRes = result.error.screenMessageRes()
                            ?: R.string.auth_error_unexpected,
                    )
                }
            }
        }
    }

    private fun updateField(field: String, transform: (ProfileEditUiState) -> ProfileEditUiState) {
        val current = _state.value
        if (current.isSaving) return
        val updated = transform(current)
        if (updated == current) return
        val applied = updated.copy(
            errors = current.errors - field,
            messageRes = null,
            errorRes = null,
        )
        _state.value = applied
        persistDraft(applied)
    }

    private fun persistDraft(state: ProfileEditUiState) {
        savedStateHandle[KEY_FULL_NAME] = state.fullName
        savedStateHandle[KEY_PHONE] = state.phone
    }

    companion object {
        private const val KEY_FULL_NAME = "profileEdit.fullName"
        private const val KEY_PHONE = "profileEdit.phone"

        fun factory(authRepository: AuthRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(ProfileEditViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return ProfileEditViewModel(authRepository) as T
                }

                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T {
                    require(modelClass.isAssignableFrom(ProfileEditViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return ProfileEditViewModel(
                        authRepository,
                        savedStateHandle = extras.createSavedStateHandle(),
                    ) as T
                }
            }
    }
}
