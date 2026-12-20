package com.lebgaa.catchlog.ui.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.sync.ConnectivityMonitor
import com.lebgaa.catchlog.domain.model.DeleteAccountInput
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class DeleteAccountUiState(
    val email: String = "",
    val fullName: String = "",
    val role: UserRole? = null,
    val businessName: String = "",
    val currencyCode: String = "",
    val pendingCount: Int = 0,
    val isOnline: Boolean = true,
    val confirmationEmail: String = "",
    val isDeleting: Boolean = false,
    @param:StringRes val errorRes: Int? = null,
    @param:StringRes val emailErrorRes: Int? = null,
)

class DeleteAccountViewModel(
    private val authRepository: AuthRepository,
    private val businessRepository: BusinessRepository,
    private val pendingChangesRepository: PendingChangesRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(
        DeleteAccountUiState(isOnline = connectivityMonitor.isOnline()),
    )
    val state: StateFlow<DeleteAccountUiState> = _state

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            combine(
                authRepository.observeSession(),
                authRepository.observeProfile(),
                businessRepository.observeBusiness(),
                pendingChangesRepository.observePendingCount(),
                connectivityMonitor.observeOnline(),
            ) { session, profile, business, pendingCount, isOnline ->
                DeleteAccountSnapshot(session, profile, business, pendingCount, isOnline)
            }.collect { snapshot ->
                _state.value = _state.value.copy(
                    email = (snapshot.session as? SessionState.Authenticated)?.email.orEmpty(),
                    fullName = snapshot.profile?.fullName.orEmpty(),
                    role = snapshot.profile?.role,
                    businessName = snapshot.business?.name.orEmpty(),
                    currencyCode = snapshot.business?.currencyCode.orEmpty(),
                    pendingCount = snapshot.pendingCount,
                    isOnline = snapshot.isOnline,
                )
            }
        }
    }

    fun onConfirmationEmailChanged(value: String) {
        val current = _state.value
        if (current.isDeleting) return
        _state.value = current.copy(
            confirmationEmail = value,
            emailErrorRes = null,
            errorRes = null,
        )
    }

    fun deleteAccount() {
        val current = _state.value
        if (current.isDeleting) return
        val confirmation = current.confirmationEmail.trim()
        if (confirmation.isEmpty()) {
            _state.value = current.copy(
                emailErrorRes = R.string.delete_account_confirmation_required,
            )
            return
        }
        if (!confirmation.equals(current.email.trim(), ignoreCase = true)) {
            _state.value = current.copy(
                emailErrorRes = R.string.delete_account_email_mismatch,
            )
            return
        }
        if (!connectivityMonitor.isOnline() || !current.isOnline) {
            _state.value = current.copy(
                errorRes = R.string.delete_account_offline_error,
            )
            return
        }
        _state.value = current.copy(
            isDeleting = true,
            errorRes = null,
            emailErrorRes = null,
        )
        val scope = workScope ?: viewModelScope
        scope.launch {
            try {
                when (val result = authRepository.deleteAccount(DeleteAccountInput(confirmation))) {
                    is AppResult.Success -> {
                        _state.value = _state.value.copy(isDeleting = false)
                    }

                    is AppResult.Failure -> {
                        _state.value = _state.value.copy(
                            isDeleting = false,
                            errorRes = when (val error = result.error) {
                                is AppError.Validation -> {
                                    val field = error.fieldErrors.firstOrNull {
                                        it.field == "confirmationEmail"
                                    }
                                    if (field != null) {
                                        _state.value = _state.value.copy(
                                            isDeleting = false,
                                            emailErrorRes = R.string.delete_account_email_mismatch,
                                        )
                                        return@launch
                                    }
                                    R.string.delete_account_failed
                                }

                                AppError.PermissionDenied ->
                                    R.string.delete_account_blocked_open_trips

                                AppError.NetworkRequired -> R.string.auth_error_network_required
                                AppError.AuthenticationRequired ->
                                    R.string.auth_error_authentication_required

                                else -> R.string.delete_account_failed
                            },
                        )
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _state.value = _state.value.copy(
                    isDeleting = false,
                    errorRes = R.string.delete_account_failed,
                )
            }
        }
    }

    private data class DeleteAccountSnapshot(
        val session: SessionState,
        val profile: com.lebgaa.catchlog.domain.model.UserProfile?,
        val business: com.lebgaa.catchlog.domain.model.Business?,
        val pendingCount: Int,
        val isOnline: Boolean,
    )

    companion object {
        fun factory(
            authRepository: AuthRepository,
            businessRepository: BusinessRepository,
            pendingChangesRepository: PendingChangesRepository,
            connectivityMonitor: ConnectivityMonitor,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(DeleteAccountViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return DeleteAccountViewModel(
                    authRepository,
                    businessRepository,
                    pendingChangesRepository,
                    connectivityMonitor,
                ) as T
            }
        }
    }
}
