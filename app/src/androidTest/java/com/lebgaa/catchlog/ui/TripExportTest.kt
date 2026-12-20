package com.lebgaa.catchlog.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripExportTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun vessel() = Vessel(
        id = "v1", businessId = "business-1", name = "Amira", registrationNumber = null, notes = null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun trip(status: TripStatus) = Trip(
        id = "t1", businessId = "business-1", tripReference = "TR-20261220-ABC123", vesselId = "v1",
        captainId = "captain-1", captainNameSnapshot = "Captain One", status = status,
        departureAt = 1_765_000_000_000L, returnAt = null, generalArea = "North Bank", notes = null,
        submittedAt = if (status == TripStatus.SUBMITTED) 1_765_100_000_000L else null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun launch(role: UserRole, status: TripStatus) {
        val store = authenticatedStore(role).apply {
            vessels.value = listOf(vessel())
            trips.value = listOf(trip(status))
        }
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun openDetail(status: TripStatus) {
        onView(withId(R.id.tripsButton)).perform(click())
        val statusRes = when (status) {
            TripStatus.DRAFT -> R.string.trip_status_draft
            TripStatus.ACTIVE -> R.string.trip_status_active
            TripStatus.SUBMITTED -> R.string.trip_status_submitted
        }
        onView(withText(statusRes)).perform(click())
        onView(withText(R.string.trip_detail_title)).check(matches(isDisplayed()))
    }

    @Test
    fun ownerAndSubmittedTripShowEnabledExportAction() {
        launch(UserRole.OWNER, TripStatus.DRAFT)
        openDetail(TripStatus.DRAFT)
        onView(withId(R.id.exportButton)).check(matches(isDisplayed()))
        onView(withId(R.id.exportButton)).check(matches(withText(R.string.trip_export_csv)))
        onView(withId(R.id.exportButton)).check(matches(isEnabled()))

        scenario?.close()
        AppGraphProvider.reset()
        launch(UserRole.CAPTAIN, TripStatus.SUBMITTED)
        openDetail(TripStatus.SUBMITTED)
        onView(withId(R.id.exportButton)).check(matches(isDisplayed()))
        onView(withId(R.id.exportButton)).check(matches(isEnabled()))
    }
}
