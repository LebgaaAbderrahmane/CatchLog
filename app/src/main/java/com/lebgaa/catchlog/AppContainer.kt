package com.lebgaa.catchlog

import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import android.content.Context

/**
 * Small manual dependency container. Feature screens receive repositories through it rather
 * than constructing Supabase or Room clients, and tests can install deterministic fakes.
 */
interface AppContainer {
    val backendConfigured: Boolean
    val authRepository: AuthRepository
    val pendingChangesRepository: PendingChangesRepository
}
