package com.lebgaa.catchlog.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class TripSearchFilterTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun millis(value: String): Long = Instant.parse(value).toEpochMilli()

    private fun vessel(id: String, name: String) = Vessel(
        id = id, businessId = "business-1", name = name, registrationNumber = null, notes = null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun trip(
        id: String,
        reference: String,
        status: TripStatus,
        departure: String,
        vesselId: String,
        area: String?,
        notes: String?,
        localUpdatedAt: Long = 1L,
    ) = Trip(
        id = id, businessId = "business-1", tripReference = reference, vesselId = vesselId,
        captainId = "captain-1", captainNameSnapshot = "Captain One", status = status,
        departureAt = millis(departure), returnAt = null, generalArea = area, notes = notes,
        submittedAt = if (status == TripStatus.SUBMITTED) millis(departure) + 1000 else null,
        createdAt = 1L, localUpdatedAt = localUpdatedAt, remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN, lastSyncError = null, deletedAt = null,
    )

    private fun launch(store: FakeCatchLogStore) {
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun openTrips() {
        onView(withId(R.id.tripsButton)).perform(click())
        onView(withText(R.string.trips_title)).check(matches(isDisplayed()))
    }

    private fun fixtureStore(): FakeCatchLogStore = authenticatedStore(UserRole.OWNER).apply {
        vessels.value = listOf(vessel("v1", "Amira"), vessel("v2", "Salam"))
        trips.value = listOf(
            trip("t1", "TR-20261215-AAAAAA", TripStatus.DRAFT, "2026-12-15T10:00:00Z", "v1", "North Bank", "Calm sea", 10L),
            trip("t2", "TR-20261220-BBBBBB", TripStatus.ACTIVE, "2026-12-20T10:00:00Z", "v2", "East Shelf", "Tuna run", 30L),
            trip("t3", "TR-20261210-CCCCCC", TripStatus.SUBMITTED, "2026-12-10T10:00:00Z", "v1", "North Bank", "Submitted", 20L),
        )
    }

    @Test
    fun searchStatusFilterValidationResetAndRotation() {
        launch(fixtureStore())
        openTrips()
        onView(withId(R.id.resultCount)).check(matches(withText("3 trips")))

        onView(withId(R.id.searchEdit)).perform(replaceText("north"))
        onView(withId(R.id.resultCount)).check(matches(withText("2 trips")))
        onView(withText("TR-20261215-AAAAAA")).check(matches(isDisplayed()))
        onView(withText("TR-20261220-BBBBBB")).check(matches(org.hamcrest.Matchers.not(isDisplayed())))

        onView(withId(R.id.statusDraftButton)).perform(click())
        onView(withId(R.id.resultCount)).check(matches(withText("1 trip")))
        onView(withText("TR-20261215-AAAAAA")).check(matches(isDisplayed()))

        onView(withId(R.id.fromEdit)).perform(replaceText("not-a-date"))
        onView(
            allOf(
                withText(R.string.validation_invalid_format),
                isDescendantOfA(withId(R.id.fromLayout)),
            ),
        ).check(matches(isDisplayed()))

        scenario?.recreate()
        onView(withText(R.string.trips_title)).check(matches(isDisplayed()))
        onView(withId(R.id.searchEdit)).check(matches(withText("north")))
        onView(withId(R.id.resultCount)).check(matches(withText("1 trip")))

        onView(withId(R.id.clearFiltersButton)).perform(click())
        onView(withId(R.id.searchEdit)).check(matches(withText("")))
        onView(withId(R.id.resultCount)).check(matches(withText("3 trips")))
    }

    @Test
    fun noResultsDiffersFromEmptyTripList() {
        val store = fixtureStore()
        launch(store)
        openTrips()
        onView(withId(R.id.searchEdit)).perform(replaceText("%_"))
        onView(withText(R.string.trip_no_results_title)).check(matches(isDisplayed()))
        onView(withText(R.string.trip_no_results_message)).check(matches(isDisplayed()))
        onView(withId(R.id.clearFiltersButton)).perform(click())
        onView(withId(R.id.resultCount)).check(matches(withText("3 trips")))

        scenario?.close()
        AppGraphProvider.reset()
        val emptyStore = authenticatedStore(UserRole.CAPTAIN)
        launch(emptyStore)
        openTrips()
        onView(withText(R.string.trip_empty_title)).check(matches(isDisplayed()))
        onView(withText(R.string.trip_empty_message)).check(matches(isDisplayed()))
    }
}
