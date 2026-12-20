package com.lebgaa.catchlog

import android.content.Context
import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.auth.RoomPendingChangesRepository
import com.lebgaa.catchlog.data.auth.SupabaseAuthGateway
import com.lebgaa.catchlog.data.auth.SupabaseAuthRepository
import com.lebgaa.catchlog.data.auth.SupabaseClientProvider
import com.lebgaa.catchlog.data.auth.UnconfiguredAuthRepository
import com.lebgaa.catchlog.data.business.SupabaseBusinessRepository
import com.lebgaa.catchlog.data.business.SupabaseInviteGateway
import com.lebgaa.catchlog.data.business.UnconfiguredInviteGateway
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.data.local.RoomTransactionRunner
import com.lebgaa.catchlog.data.repository.RoomReportRepository
import com.lebgaa.catchlog.data.repository.RoomTripEntryRepository
import com.lebgaa.catchlog.data.repository.RoomTripRepository
import com.lebgaa.catchlog.data.repository.RoomVesselRepository
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext
    private val database: CatchLogDatabase by lazy {
        CatchLogDatabase.open(appContext)
    }
    private val supabaseProvider: SupabaseClientProvider by lazy {
        SupabaseClientProvider(
            url = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        )
    }

    override val backendConfigured: Boolean
        get() = supabaseProvider.isConfigured

    override val pendingChangesRepository: PendingChangesRepository by lazy {
        RoomPendingChangesRepository(database)
    }

    override val authRepository: AuthRepository by lazy {
        val client = supabaseProvider.client
        if (client != null) {
            SupabaseAuthRepository(
                gateway = SupabaseAuthGateway(client),
                profileDao = database.profileDao(),
                businessDao = database.businessDao(),
            )
        } else {
            UnconfiguredAuthRepository()
        }
    }

    override val businessRepository: BusinessRepository by lazy {
        val client = supabaseProvider.client
        SupabaseBusinessRepository(
            authRepository = authRepository,
            businessDao = database.businessDao(),
            inviteGateway = if (client != null) {
                SupabaseInviteGateway(client)
            } else {
                UnconfiguredInviteGateway()
            },
        )
    }

    override val membershipProvider: MembershipProvider by lazy {
        AuthMembershipProvider(authRepository)
    }

    private val transactionRunner: RoomTransactionRunner by lazy {
        RoomTransactionRunner(database)
    }

    override val vesselRepository: VesselRepository by lazy {
        RoomVesselRepository(
            database = database,
            membershipProvider = membershipProvider,
            transactionRunner = transactionRunner,
        )
    }

    override val tripRepository: TripRepository by lazy {
        RoomTripRepository(
            database = database,
            membershipProvider = membershipProvider,
            transactionRunner = transactionRunner,
        )
    }

    override val tripEntryRepository: TripEntryRepository by lazy {
        RoomTripEntryRepository(
            database = database,
            membershipProvider = membershipProvider,
            transactionRunner = transactionRunner,
        )
    }

    override val reportRepository: ReportRepository by lazy {
        RoomReportRepository(
            database = database,
            membershipProvider = membershipProvider,
            transactionRunner = transactionRunner,
        )
    }
}
