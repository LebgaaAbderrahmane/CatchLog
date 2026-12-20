package com.lebgaa.catchlog.ui

import com.lebgaa.catchlog.AppContainer
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.data.auth.AuthMembershipProvider
import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeBusinessRepository
import com.lebgaa.catchlog.data.fake.FakeReportRepository
import com.lebgaa.catchlog.data.fake.FakeSyncRepository
import com.lebgaa.catchlog.data.fake.FakeTripEntryRepository
import com.lebgaa.catchlog.data.fake.FakeTripRepository
import com.lebgaa.catchlog.data.fake.FakeVesselRepository
import com.lebgaa.catchlog.data.sync.ConnectivityMonitor
import com.lebgaa.catchlog.data.sync.MutableConnectivityMonitor
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.common.MembershipProvider
import com.lebgaa.catchlog.domain.model.Business
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.UserProfile
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.repository.AuthRepository
import com.lebgaa.catchlog.domain.repository.BusinessRepository
import com.lebgaa.catchlog.domain.repository.ReportRepository
import com.lebgaa.catchlog.domain.repository.SyncRepository
import com.lebgaa.catchlog.domain.repository.TripEntryRepository
import com.lebgaa.catchlog.domain.repository.TripRepository
import com.lebgaa.catchlog.domain.repository.VesselRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class TestPendingChangesRepository(initialCount: Int = 0) : PendingChangesRepository {
    val count = MutableStateFlow(initialCount)
    override fun observePendingCount(): Flow<Int> = count
}

class TestAppContainer(
    override val backendConfigured: Boolean,
    override val authRepository: AuthRepository,
    override val businessRepository: BusinessRepository,
    override val vesselRepository: VesselRepository,
    override val tripRepository: TripRepository,
    override val tripEntryRepository: TripEntryRepository,
    override val reportRepository: ReportRepository,
    override val membershipProvider: MembershipProvider,
    override val pendingChangesRepository: PendingChangesRepository,
    override val syncRepository: SyncRepository,
    override val connectivityMonitor: ConnectivityMonitor,
    override val splashMinimumDurationMillis: Long = 0L,
) : AppContainer

fun installTestContainer(
    store: FakeCatchLogStore,
    pendingChangesRepository: PendingChangesRepository = TestPendingChangesRepository(),
    backendConfigured: Boolean = true,
    syncRepository: SyncRepository = FakeSyncRepository(store),
    connectivityMonitor: ConnectivityMonitor = MutableConnectivityMonitor(true),
) {
    val authRepository = FakeAuthRepository(store)
    AppGraphProvider.installForTests {
        TestAppContainer(
            backendConfigured = backendConfigured,
            authRepository = authRepository,
            businessRepository = FakeBusinessRepository(store),
            vesselRepository = FakeVesselRepository(store),
            tripRepository = FakeTripRepository(store),
            tripEntryRepository = FakeTripEntryRepository(store),
            reportRepository = FakeReportRepository(store),
            membershipProvider = AuthMembershipProvider(authRepository),
            pendingChangesRepository = pendingChangesRepository,
            syncRepository = syncRepository,
            connectivityMonitor = connectivityMonitor,
        )
    }
}

fun authenticatedStore(
    role: UserRole = UserRole.OWNER,
): FakeCatchLogStore {
    val userId = if (role == UserRole.OWNER) "owner-1" else "captain-1"
    val profile = UserProfile(
        id = userId,
        fullName = if (role == UserRole.OWNER) "Owner One" else "Captain One",
        phone = null,
        businessId = "business-1",
        role = role,
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = 1_000L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )
    val business = Business(
        id = "business-1",
        ownerId = "owner-1",
        name = "Business One",
        currencyCode = "DZD",
        createdAt = 1_000L,
        localUpdatedAt = 1_000L,
        remoteUpdatedAt = 1_000L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
    )
    return FakeCatchLogStore(
        clock = { 2_000L },
        initialSession = SessionState.Authenticated(userId, "$userId@example.test"),
        initialProfile = profile,
        initialBusiness = business,
    )
}
