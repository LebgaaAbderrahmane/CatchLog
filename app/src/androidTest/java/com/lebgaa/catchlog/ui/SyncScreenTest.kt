package com.lebgaa.catchlog.ui
import androidx.test.espresso.action.ViewActions.scrollTo

import android.content.Context
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.StubSyncRepository
import com.lebgaa.catchlog.data.sync.MutableConnectivityMonitor
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.SyncSummary
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.ui.main.MainActivity
import com.lebgaa.catchlog.ui.sync.SyncText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncScreenTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    @Test
    fun landingSummaryAndSyncScreenRenderPendingOfflineConflictAndCleanStates() {
        val repository = StubSyncRepository(SyncStatus(pendingCount = 2))
        val monitor = MutableConnectivityMonitor(true)
        installTestContainer(
            store = authenticatedStore(),
            syncRepository = repository,
            connectivityMonitor = monitor,
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)

        openSync()
        waitForText(context.getString(R.string.sync_state_pending))
        waitForText(context.getString(R.string.sync_detail_pending, 2))
        waitForText(context.getString(R.string.sync_pending_value, 2))

        monitor.online.value = false
        waitForText(context.getString(R.string.sync_offline_message))

        monitor.online.value = true
        repository.status.value = SyncStatus(
            pendingCount = 2,
            conflictTripIds = setOf("trip-b", "trip-a"),
        )
        waitForText(context.getString(R.string.sync_state_conflicts))
        waitForText(
            context.getString(R.string.sync_conflicts_value, "trip-a\ntrip-b"),
        )

        val completedAt = 1_700_000_000_000L
        repository.status.value = SyncStatus(
            pendingCount = 0,
            conflictTripIds = emptySet(),
            lastSuccessfulSyncAt = completedAt,
        )
        waitForText(context.getString(R.string.sync_state_clean))
        waitForText(
            context.getString(
                R.string.sync_last_success_value,
                SyncText.formatUtcTimestamp(completedAt),
            ),
        )

        scenario?.recreate()
        waitForText(context.getString(R.string.sync_state_clean))
    }

    @Test
    fun manualSyncOnlineCallsRepositoryAndShowsSummary() {
        val repository = StubSyncRepository(SyncStatus(pendingCount = 1))
        val monitor = MutableConnectivityMonitor(true)
        repository.onSync = {
            repository.status.value = SyncStatus(
                pendingCount = 0,
                lastSuccessfulSyncAt = 3_000L,
            )
            AppResult.Success(
                SyncSummary(
                    pushedCount = 2,
                    pulledCount = 5,
                    pendingCount = 0,
                    conflictTripIds = emptySet(),
                    completedAt = 3_000L,
                ),
            )
        }
        installTestContainer(
            store = authenticatedStore(),
            syncRepository = repository,
            connectivityMonitor = monitor,
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)

        openSync()
        onView(withId(R.id.syncNowButton)).perform(click())

        waitForText(context.getString(R.string.sync_summary_success, 2, 5))
        waitForText(context.getString(R.string.sync_state_clean))
        assertEquals(1, repository.syncCalls)
    }

    @Test
    fun manualSyncOfflineShowsMessageWithoutCallingRepository() {
        val repository = StubSyncRepository(SyncStatus(pendingCount = 1))
        val monitor = MutableConnectivityMonitor(false)
        installTestContainer(
            store = authenticatedStore(),
            syncRepository = repository,
            connectivityMonitor = monitor,
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)

        openSync()
        onView(withId(R.id.syncNowButton)).perform(click())

        waitForText(context.getString(R.string.sync_offline_tap_message))
        assertEquals(0, repository.syncCalls)
    }

    private fun openSync() {
        onView(withId(R.id.profileButton)).perform(click())
        waitForView(withToolbarTitle(R.string.nav_profile_title))
        onView(withId(R.id.syncButton)).perform(scrollTo(), click())
        waitForView(withToolbarTitle(R.string.nav_sync_title))
    }

    private fun waitForText(text: String) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withText(text)).check(matches(isDisplayed()))
                return
            } catch (_: Throwable) {
                SystemClock.sleep(50)
            }
        }
        throw AssertionError("Timed out waiting for text: $text")
    }

    @Suppress("unused")
    private fun waitForText(@StringRes textRes: Int) = waitForText(context.getString(textRes))
}
