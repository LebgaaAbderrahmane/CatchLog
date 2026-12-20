package com.lebgaa.catchlog.ui.business

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.CaptainInvite
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OwnerInviteUiState(
    val businessName: String = "",
    val currencyCode: String = "",
    val invite: CaptainInvite? = null,
    val isGenerating: Boolean = false,
    @param:StringRes val errorRes: Int? = null,
)

@StringRes
fun AppError.inviteMessageRes(): Int = when (this) {
    AppError.NetworkRequired -> R.string.invite_error_offline
    AppError.PermissionDenied -> R.string.invite_error_owner_only
    AppError.AuthenticationRequired -> R.string.auth_error_authentication_required
    else -> R.string.invite_error_unexpected
}

class OwnerInviteViewModel(
    private val businessRepository: BusinessRepository,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(OwnerInviteUiState())
    val state: StateFlow<OwnerInviteUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            businessRepository.observeBusiness().collect { business ->
                _state.update {
                    it.copy(
                        businessName = business?.name.orEmpty(),
                        currencyCode = business?.currencyCode.orEmpty(),
                    )
                }
            }
        }
    }

    fun generateInvite() {
        val current = _state.value
        if (current.isGenerating) return
        _state.value = current.copy(isGenerating = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = businessRepository.createCaptainInvite()) {
                is AppResult.Success -> {
                    _state.update {
                        it.copy(
                            invite = result.value,
                            isGenerating = false,
                            errorRes = null,
                        )
                    }
                }

                is AppResult.Failure -> {
                    _state.update {
                        it.copy(
                            isGenerating = false,
                            errorRes = result.error.inviteMessageRes(),
                        )
                    }
                }
            }
        }
    }

    companion object {
        fun factory(businessRepository: BusinessRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(OwnerInviteViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return OwnerInviteViewModel(businessRepository) as T
                }
            }
    }
}
