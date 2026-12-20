package com.lebgaa.catchlog.ui.session

import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

enum class AppSessionRoute {
    Loading,
    Auth,
    OwnerHome,
    CaptainHome,
    MembershipSetup,
    Unassigned,
}

object SessionRouteResolver {
    fun resolve(session: SessionState, profile: UserProfile?): AppSessionRoute = when (session) {
        SessionState.Loading -> AppSessionRoute.Loading
        SessionState.Unauthenticated -> AppSessionRoute.Auth
        is SessionState.Authenticated -> {
            val membership = profile?.takeIf { it.id == session.userId }
            when {
                membership == null -> AppSessionRoute.MembershipSetup
                membership.businessId != null && membership.role == UserRole.OWNER ->
                    AppSessionRoute.OwnerHome
                membership.businessId != null && membership.role == UserRole.CAPTAIN ->
                    AppSessionRoute.CaptainHome
                else -> AppSessionRoute.Unassigned
            }
        }
    }
}

class AppSessionViewModel(
    private val authRepository: AuthRepository,
) : androidx.lifecycle.ViewModel() {

    fun observeRoute(): Flow<AppSessionRoute> = combine(
        authRepository.observeSession(),
        authRepository.observeProfile(),
        SessionRouteResolver::resolve,
    )

    companion object {
        fun factory(authRepository: AuthRepository): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(AppSessionViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return AppSessionViewModel(authRepository) as T
                }
            }
    }
}
