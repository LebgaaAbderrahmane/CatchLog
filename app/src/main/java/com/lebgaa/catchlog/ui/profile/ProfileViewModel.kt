package com.lebgaa.catchlog.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.ui.auth.screenMessageRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class ProfileUiState(
    val fullName: String = "",
    val email: String = "",
    val role: UserRole? = null,
    val businessId: String? = null,
    val businessName: String = "",
    val currencyCode: String = "",
    val pendingCount: Int = 0,
    val isLoggingOut: Boolean = false,
    val errorRes: Int? = null,
)

sealed interface ProfileEvent {
    data class ShowLogoutWarning(val pendingCount: Int) : ProfileEvent
}

class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val businessRepository: BusinessRepository,
    private val pendingChangesRepository: PendingChangesRepository,
    private val workScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state

    private val _events = Channel<ProfileEvent>(Channel.BUFFERED)
    val events: Flow<ProfileEvent> = _events.receiveAsFlow()

    init {
        val scope = workScope ?: viewModelScope
        scope.launch {
            combine(
                authRepository.observeSession(),
                authRepository.observeProfile(),
                pendingChangesRepository.observePendingCount(),
                businessRepository.observeBusiness(),
            ) { session, profile, pendingCount, business ->
                ProfileSnapshot(session, profile, pendingCount, business)
            }.collect { snapshot ->
                val email = (snapshot.session as? SessionState.Authenticated)?.email.orEmpty()
                _state.value = _state.value.copy(
                    fullName = snapshot.profile?.fullName.orEmpty(),
                    email = email,
                    role = snapshot.profile?.role,
                    businessId = snapshot.profile?.businessId,
                    businessName = snapshot.business?.name.orEmpty(),
                    currencyCode = snapshot.business?.currencyCode.orEmpty(),
                    pendingCount = snapshot.pendingCount,
                )
            }
        }
    }

    fun onLogoutRequested() {
        val current = _state.value
        if (current.isLoggingOut) return
        if (current.pendingCount > 0) {
            _events.trySend(ProfileEvent.ShowLogoutWarning(current.pendingCount))
        } else {
            performLogout()
        }
    }

    fun onLogoutConfirmed() {
        performLogout()
    }

    private fun performLogout() {
        val current = _state.value
        if (current.isLoggingOut) return
        _state.value = current.copy(isLoggingOut = true, errorRes = null)
        val scope = workScope ?: viewModelScope
        scope.launch {
            when (val result = authRepository.logout()) {
                is AppResult.Success -> {
                    _state.value = _state.value.copy(isLoggingOut = false)
                }

                is AppResult.Failure -> {
                    _state.value = _state.value.copy(
                        isLoggingOut = false,
                        errorRes = result.error.screenMessageRes(),
                    )
                }
            }
        }
    }

    private data class ProfileSnapshot(
        val session: SessionState,
        val profile: com.lebgaa.catchlog.domain.model.UserProfile?,
        val pendingCount: Int,
        val business: com.lebgaa.catchlog.domain.model.Business?,
    )

    companion object {
        fun factory(
            authRepository: AuthRepository,
            businessRepository: BusinessRepository,
            pendingChangesRepository: PendingChangesRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ProfileViewModel::class.java)) {
                    "Unknown ViewModel class: ${modelClass.name}"
                }
                return ProfileViewModel(
                    authRepository = authRepository,
                    businessRepository = businessRepository,
                    pendingChangesRepository = pendingChangesRepository,
                ) as T
            }
        }
    }
}
