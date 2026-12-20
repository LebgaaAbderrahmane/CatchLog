package com.lebgaa.catchlog

import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.sync.ConnectivityMonitor
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository

/**
 * Small manual dependency container. Feature screens receive repositories through it rather
 * than constructing Supabase or Room clients, and tests can install deterministic fakes.
 */
interface AppContainer {
    val backendConfigured: Boolean
    val authRepository: AuthRepository
    val businessRepository: BusinessRepository
    val vesselRepository: VesselRepository
    val tripRepository: TripRepository
    val tripEntryRepository: TripEntryRepository
    val reportRepository: ReportRepository
    val membershipProvider: MembershipProvider
    val pendingChangesRepository: PendingChangesRepository
    val syncRepository: SyncRepository
    val connectivityMonitor: ConnectivityMonitor

    /** Minimum branded in-app splash hold on fresh process start; tests override to 0. */
    val splashMinimumDurationMillis: Long
        get() = 820L
}
