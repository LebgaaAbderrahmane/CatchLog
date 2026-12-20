package com.lebgaa.catchlog.data.sync

import com.lebgaa.catchlog.data.auth.PendingChangesRepository
import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.workers.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncCoordinatorTest {
    private class TestPendingChangesRepository(initial: Int = 0) : PendingChangesRepository {
        val count = MutableStateFlow(initial)
        override fun observePendingCount(): Flow<Int> = count
    }

    private class RecordingScheduler : SyncScheduler {
        val log = mutableListOf<String>()
        override fun schedule(accountKey: String) {
            log += "schedule:$accountKey"
        }

        override fun cancel(accountKey: String) {
            log += "cancel:$accountKey"
        }
    }

    @Test
    fun schedulesOnLoginAndLocalEditsAndCancelsOnLogoutAndAccountSwitch() {
        val store = FakeCatchLogStore(initialSession = SessionState.Unauthenticated)
        val pending = TestPendingChangesRepository()
        val localChanges = MutableStateFlow(0L).map { }
        val scheduler = RecordingScheduler()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val coordinator = SyncCoordinator(
            authRepository = FakeAuthRepository(store),
            pendingChangesRepository = pending,
            localChanges = localChanges,
            scheduler = scheduler,
            scope = scope,
        )
        try {
            coordinator.start()
            assertEquals(emptyList<String>(), scheduler.log)

            store.session.value = SessionState.Authenticated("user-a", "a@example.test")
            assertEquals(listOf("schedule:user-a"), scheduler.log)

            scheduler.log.clear()
            pending.count.value = 2
            assertEquals(listOf("schedule:user-a"), scheduler.log)

            scheduler.log.clear()
            store.session.value = SessionState.Authenticated("user-b", "b@example.test")
            assertEquals(
                listOf("cancel:user-a", "schedule:user-b"),
                scheduler.log,
            )

            scheduler.log.clear()
            pending.count.value = 0
            assertEquals(emptyList<String>(), scheduler.log)

            pending.count.value = 1
            assertEquals(listOf("schedule:user-b"), scheduler.log)

            scheduler.log.clear()
            store.session.value = SessionState.Unauthenticated
            assertEquals(listOf("cancel:user-b"), scheduler.log)

            scheduler.log.clear()
            pending.count.value = 3
            assertEquals(emptyList<String>(), scheduler.log)
        } finally {
            coordinator.stop()
            scope.cancel()
        }
    }
}
