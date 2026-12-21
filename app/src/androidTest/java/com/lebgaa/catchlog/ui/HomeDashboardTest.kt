package com.lebgaa.catchlog.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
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
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeDashboardTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun vessel(id: String, name: String) = Vessel(
        id = id, businessId = "business-1", name = name, registrationNumber = null, notes = null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun trip(id: String, reference: String, status: TripStatus) = Trip(
        id = id, businessId = "business-1", tripReference = reference, vesselId = "v1",
        captainId = "captain-1", captainNameSnapshot = "Captain One", status = status,
        departureAt = 1_765_000_000_000L, returnAt = null, generalArea = "North Bank", notes = null,
        submittedAt = if (status == TripStatus.SUBMITTED) 1_765_100_000_000L else null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun launch() {
        val store = authenticatedStore(UserRole.OWNER).apply {
            vessels.value = listOf(vessel("v1", "Amira"))
            trips.value = listOf(
                trip("t-active", "TR-20261220-ACTIVE", TripStatus.ACTIVE),
                trip("t-draft", "TR-20261218-DRAFT1", TripStatus.DRAFT),
            )
        }
        installTestContainer(store, pendingChangesRepository = TestPendingChangesRepository(2))
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @Test
    fun homeShowsStatsAttentionFeaturedTripAndBottomNavigation() {
        launch()
        waitForText("At a glance")
        onView(withId(R.id.homeMoneyCard)).check(matches(isDisplayed()))
        onView(withId(R.id.homeMoneyResult)).check(matches(withText("0.00 DZD")))
        onView(withId(R.id.statTripsCount)).check(matches(withText("2")))
        onView(withId(R.id.statActiveCount)).check(matches(withText("1")))
        onView(withId(R.id.statVesselsCount)).check(matches(withText("1")))
        onView(withId(R.id.statPendingCount)).check(matches(withText("2")))
        waitForText("2 local change(s) waiting")

        onView(withId(R.id.homeFeaturedLabel)).check(matches(withText(R.string.home_featured_label_active)))
        onView(withId(R.id.homeFeaturedReference)).check(matches(withText("TR-20261220-ACTIVE")))
        onView(withId(R.id.recentTripsList)).perform(scrollTo()).check(matches(isDisplayed()))
        onView(withId(R.id.bottomNavigation)).check(matches(isDisplayed()))

        onView(withId(R.id.vesselsButton)).perform(click())
        waitForView(withToolbarTitle(R.string.vessels_title))
        onView(withId(R.id.bottomNavigation)).check(matches(isDisplayed()))

        onView(withId(R.id.navHome)).perform(click())
        waitForText("At a glance")

        onView(withText("TR-20261218-DRAFT1")).perform(scrollTo(), click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withId(R.id.bottomNavigation)).check(matches(not(isDisplayed())))
    }

    private fun waitForText(text: String) {
        waitForView(withText(text))
    }
}
