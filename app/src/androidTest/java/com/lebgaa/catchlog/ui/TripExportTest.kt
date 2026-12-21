package com.lebgaa.catchlog.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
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

    private fun openDetail() {
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
    }

    @Test
    fun ownerHasAppBarExportAndCaptainSubmittedHasOverflowExport() {
        launch(UserRole.OWNER, TripStatus.DRAFT)
        openDetail()
        onView(withContentDescription(R.string.trip_export_csv)).check(matches(isDisplayed()))
        onView(withContentDescription(R.string.trip_export_csv)).check(matches(isEnabled()))
        onView(withContentDescription(R.string.trip_more_options)).check(doesNotExist())

        scenario?.close()
        AppGraphProvider.reset()
        launch(UserRole.CAPTAIN, TripStatus.SUBMITTED)
        openDetail()
        onView(withContentDescription(R.string.trip_more_options)).perform(click())
        waitForView(withText(R.string.trip_export_csv))
        onView(withText(R.string.trip_export_csv)).check(matches(isEnabled()))
    }
}
