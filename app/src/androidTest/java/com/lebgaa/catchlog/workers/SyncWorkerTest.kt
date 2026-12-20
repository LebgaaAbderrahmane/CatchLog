package com.lebgaa.catchlog.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.StubSyncRepository
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.result.AppError
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.ui.installTestContainer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        AppGraphProvider.reset()
    }

    @Test
    fun mapsTransientAndDeterministicErrorsToExpectedWorkResults() = runBlocking {
        val successSummary = SyncSummary(
            pushedCount = 0,
            pulledCount = 0,
            pendingCount = 0,
            conflictTripIds = emptySet(),
            completedAt = 1L,
        )
        val success = ListenableWorker.Result.success()
        val retry = ListenableWorker.Result.retry()
        val failure = ListenableWorker.Result.failure()

        val cases: List<Pair<AppResult<SyncSummary>, ListenableWorker.Result>> = listOf(
            AppResult.Success(successSummary) to success,
            AppResult.Failure(AppError.NetworkRequired) to retry,
            AppResult.Failure(AppError.Sync(SyncErrorCode.NETWORK)) to retry,
            AppResult.Failure(AppError.Sync(SyncErrorCode.UNKNOWN)) to retry,
            AppResult.Failure(AppError.Unexpected) to retry,
            AppResult.Failure(AppError.AuthenticationRequired) to failure,
            AppResult.Failure(AppError.PermissionDenied) to failure,
            AppResult.Failure(AppError.Validation(emptyList())) to failure,
            AppResult.Failure(AppError.Sync(SyncErrorCode.FORBIDDEN)) to failure,
        )

        cases.forEach { (result, expected) ->
            val repository = StubSyncRepository().apply { this.result = result }
            installTestContainer(
                store = FakeCatchLogStore(
                    initialSession = SessionState.Authenticated("captain-1", "c@example.test"),
                ),
                syncRepository = repository,
            )
            val worker = TestListenableWorkerBuilder<SyncWorker>(context).build()
            val actual = worker.doWork()
            assertTrue(
                "Expected $expected but got $actual for $result",
                expected == actual,
            )
            assertTrue(repository.syncCalls == 1)
        }
    }
}
