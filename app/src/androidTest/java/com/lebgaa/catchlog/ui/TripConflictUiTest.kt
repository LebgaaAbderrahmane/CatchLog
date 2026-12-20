package com.lebgaa.catchlog.ui

import android.content.Context
import android.os.SystemClock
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
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.fake.StubSyncRepository
import com.lebgaa.catchlog.domain.model.ConflictResolution
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.SyncStatus
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.domain.result.AppResult
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripConflictUiTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun seedStore(): FakeCatchLogStore {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.vessels.value = listOf(
            Vessel(
                id = "v1",
                businessId = "business-1",
                name = "Amira",
                registrationNumber = null,
                notes = null,
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 1L,
                syncState = SyncState.CLEAN,
                lastSyncError = null,
                deletedAt = null,
            ),
        )
        store.trips.value = listOf(
            Trip(
                id = "t1",
                businessId = "business-1",
                tripReference = "TR-20261220-ABC123",
                vesselId = "v1",
                captainId = "captain-1",
                captainNameSnapshot = "Captain One",
                status = TripStatus.DRAFT,
                departureAt = 1_000_000L,
                returnAt = null,
                generalArea = "North",
                notes = "Local edit",
                submittedAt = null,
                createdAt = 1L,
                localUpdatedAt = 50_000L,
                remoteUpdatedAt = 10_000L,
                syncState = SyncState.CONFLICT,
                lastSyncError = SyncErrorCode.CONFLICT,
                deletedAt = null,
            ),
        )
        store.touch()
        return store
    }

    private fun launch(store: FakeCatchLogStore, sync: StubSyncRepository) {
        installTestContainer(store, syncRepository = sync)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun openConflictedTrip() {
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText(context.getString(R.string.trips_title))
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForText(context.getString(R.string.trip_detail_title))
        waitForText(context.getString(R.string.trip_conflict_title))
    }

    @Test
    fun useServerRequiresConfirmationAndRestoresServerChoice() {
        val store = seedStore()
        val sync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        sync.onResolveConflict = { _, _ ->
            sync.status.value = sync.status.value.copy(conflictTripIds = emptySet())
            AppResult.Success(Unit)
        }
        launch(store, sync)
        openConflictedTrip()

        onView(withId(R.id.keepLocalButton)).check(matches(isDisplayed()))
        onView(withId(R.id.useServerButton)).perform(click())
        waitForText(context.getString(R.string.trip_conflict_use_server_title))
        onView(withText(R.string.action_cancel)).perform(click())
        assertEquals(0, sync.resolveCalls)

        onView(withId(R.id.useServerButton)).perform(click())
        onView(withText(R.string.trip_conflict_use_server_confirm)).perform(click())
        waitUntil { sync.resolveCalls == 1 }
        assertEquals(ConflictResolution.USE_SERVER, sync.lastResolution)
        waitForText(context.getString(R.string.trip_conflict_resolved_server))
        waitUntilGone(context.getString(R.string.trip_conflict_title))
    }

    @Test
    fun keepLocalResolvesWithoutConfirmationAndEmitsLocalChoice() {
        val store = seedStore()
        val sync = StubSyncRepository(SyncStatus(conflictTripIds = setOf("t1")))
        sync.onResolveConflict = { _, _ ->
            sync.status.value = sync.status.value.copy(conflictTripIds = emptySet())
            AppResult.Success(Unit)
        }
        launch(store, sync)
        openConflictedTrip()

        onView(withId(R.id.keepLocalButton)).perform(click())
        waitUntil { sync.resolveCalls == 1 }
        assertEquals(ConflictResolution.KEEP_LOCAL, sync.lastResolution)
        waitForText(context.getString(R.string.trip_conflict_resolved_local))
        waitUntilGone(context.getString(R.string.trip_conflict_title))
    }

    private fun waitForText(text: String) {
        waitUntil {
            try {
                onView(withText(text)).check(matches(isDisplayed()))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun waitUntilGone(text: String) {
        waitUntil {
            try {
                onView(withText(text)).check(matches(not(isDisplayed())))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(50)
        }
        throw AssertionError("Timed out waiting for UI/state condition")
    }
}
