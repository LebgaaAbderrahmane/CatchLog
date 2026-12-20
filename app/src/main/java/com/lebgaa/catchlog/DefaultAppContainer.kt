package com.lebgaa.catchlog

import android.content.Context
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.auth.RoomPendingChangesRepository
import com.lebgaa.catchlog.data.auth.SupabaseAuthGateway
import com.lebgaa.catchlog.data.auth.SupabaseAuthRepository
import com.lebgaa.catchlog.data.auth.SupabaseClientProvider
import com.lebgaa.catchlog.data.auth.UnconfiguredAuthRepository
import com.lebgaa.catchlog.data.local.CatchLogDatabase
import com.lebgaa.catchlog.domain.repository.AuthRepository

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
}
