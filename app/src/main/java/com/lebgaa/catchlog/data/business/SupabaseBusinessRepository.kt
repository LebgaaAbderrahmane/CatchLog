package com.lebgaa.catchlog.data.business

import com.lebgaa.catchlog.data.local.dao.BusinessDao
import com.lebgaa.catchlog.data.local.toDomain
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.CaptainInvite
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseBusinessRepository(
    private val authRepository: AuthRepository,
    private val businessDao: BusinessDao,
    private val inviteGateway: InviteGateway,
) : BusinessRepository {

    override fun observeBusiness(): Flow<Business?> = combine(
        authRepository.observeSession(),
        authRepository.observeProfile(),
    ) { session, profile ->
        if (session is SessionState.Authenticated && profile?.id == session.userId) {
            profile.businessId
        } else {
            null
        }
    }.flatMapLatest { businessId ->
        if (businessId == null) {
            flowOf(null)
        } else {
            businessDao.observeById(businessId).map { it?.toDomain() }
        }
    }

    override suspend fun createCaptainInvite(): AppResult<CaptainInvite> {
        val session = authRepository.observeSession().first()
        if (session !is SessionState.Authenticated) {
            return AppResult.Failure(AppError.AuthenticationRequired)
        }
        val profile = authRepository.observeProfile().first()
            ?: return AppResult.Failure(AppError.PermissionDenied)
        if (profile.id != session.userId || profile.role != UserRole.OWNER || profile.businessId == null) {
            return AppResult.Failure(AppError.PermissionDenied)
        }
        val result = inviteGateway.createCaptainInvite()
        if (result is AppResult.Success && result.value.businessId != profile.businessId) {
            return AppResult.Failure(AppError.Unexpected)
        }
        return result
    }
}
