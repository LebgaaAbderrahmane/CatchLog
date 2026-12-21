package com.lebgaa.catchlog.ui

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripCrudTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun vessel(id: String = "v1", name: String = "Amira") = Vessel(
        id = id,
        businessId = "business-1",
        name = name,
        registrationNumber = "DZ-1",
        notes = null,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
    )

    private fun trip(
        id: String = "t1",
        status: TripStatus = TripStatus.DRAFT,
        captainId: String = "captain-1",
        notes: String? = "Baseline notes",
    ) = Trip(
        id = id,
        businessId = "business-1",
        tripReference = "TR-20261220-ABC123",
        vesselId = "v1",
        captainId = captainId,
        captainNameSnapshot = if (captainId == "captain-1") "Captain One" else "Captain Other",
        status = status,
        departureAt = 1_765_000_000_000L,
        returnAt = null,
        generalArea = "North Bank",
        notes = notes,
        submittedAt = if (status == TripStatus.SUBMITTED) 1_765_100_000_000L else null,
        createdAt = 1L,
        localUpdatedAt = 1L,
        remoteUpdatedAt = 1L,
        syncState = SyncState.CLEAN,
        lastSyncError = null,
        deletedAt = null,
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
        onView(withToolbarTitle(R.string.trips_title)).check(matches(isDisplayed()))
    }

    @Test
    fun captainCreatesEditsStartsAndSubmitsTripWithValidationAndRotation() {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.vessels.value = listOf(vessel())
        launch(store)
        openTrips()
        onView(withId(R.id.addTripButton)).perform(click())
        onView(withText(R.string.trip_editor_new_title)).check(matches(isDisplayed()))

        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.departureLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.vesselDropdown)).perform(click())
        selectPopupItem("Amira")
        onView(withId(R.id.departureEdit)).perform(replaceText("2026-12-20 08:00"))
        onView(withId(R.id.returnEdit)).perform(replaceText("2026-12-20 06:00"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_invalid_date_range),
                isDescendantOfA(withId(R.id.returnLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.returnEdit)).perform(replaceText("2026-12-20 16:00"))
        onView(withId(R.id.areaEdit)).perform(replaceText("North Bank"))
        onView(withId(R.id.notesEdit)).perform(replaceText("Fishing trip"))
        scenario?.recreate()
        onView(withText(R.string.trip_editor_new_title)).check(matches(isDisplayed()))
        onView(withId(R.id.departureEdit)).check(matches(withText("2026-12-20 08:00")))

        onView(withId(R.id.saveButton)).perform(click())
        val createdDeadline = android.os.SystemClock.uptimeMillis() + 5_000L
        while (store.trips.value.isEmpty() && android.os.SystemClock.uptimeMillis() < createdDeadline) {
            android.os.SystemClock.sleep(50L)
        }
        val createdReference = store.trips.value.single().tripReference
        onView(withText(createdReference)).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withContentDescription(R.string.trip_more_options)).perform(click())
        onView(withText(R.string.trip_edit)).perform(click())
        onView(withText(R.string.trip_editor_edit_title)).check(matches(isDisplayed()))
        onView(withId(R.id.areaEdit)).perform(replaceText("South Ridge"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(withToolbarTitle(R.string.trip_detail_title)).check(matches(isDisplayed()))
        onView(withText("General area: South Ridge")).perform(scrollTo()).check(matches(isDisplayed()))

        onView(withId(R.id.startButton)).perform(click())
        waitForView(
            allOf(
                withId(R.id.tripStatus),
                withText(R.string.trip_status_active),
            ),
        )
        val tripId = store.trips.value.single().id
        store.catches.value = store.catches.value + CatchEntry(
            id = "c1", businessId = "business-1", tripId = tripId, species = "Sardine",
            weightGrams = 1000L, qualityGrade = null, notes = null, createdAt = 2L,
            localUpdatedAt = 2L, remoteUpdatedAt = null, syncState = SyncState.PENDING,
            lastSyncError = null, deletedAt = null,
        )
        store.sales.value = store.sales.value + Sale(
            id = "s1", businessId = "business-1", tripId = tripId, species = "Sardine",
            weightGrams = 1000L, buyerName = null, totalAmountMinor = 1500L, soldAt = 3L,
            createdAt = 3L, localUpdatedAt = 3L, remoteUpdatedAt = null,
            syncState = SyncState.PENDING, lastSyncError = null, deletedAt = null,
        )
        store.touch()
        onView(withId(R.id.submitButton)).perform(click())
        waitForView(
            allOf(
                withId(R.id.tripStatus),
                withText(R.string.trip_status_submitted),
            ),
        )
        onView(withText(R.string.trip_read_only_submitted)).perform(scrollTo()).check(matches(isDisplayed()))
        onView(withId(R.id.startButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.submitButton)).check(matches(not(isDisplayed())))
    }

    @Test
    fun tripEditorDateFieldsOpenDateThenTimePickers() {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.vessels.value = listOf(vessel())
        launch(store)
        openTrips()
        onView(withId(R.id.addTripButton)).perform(click())
        onView(withText(R.string.trip_editor_new_title)).check(matches(isDisplayed()))

        onView(withId(R.id.departureEdit)).perform(click())
        waitForView(withId(android.R.id.button1))
        onView(withId(android.R.id.button1)).perform(click())
        waitForView(withId(android.R.id.button1))
        onView(withId(android.R.id.button1)).perform(click())
        onView(withId(R.id.departureEdit)).check(matches(not(withText(""))))
    }

    @Test
    fun ownerSeesReadOnlyTripDetail() {
        val store = authenticatedStore(UserRole.OWNER)
        store.vessels.value = listOf(vessel())
        store.trips.value = listOf(trip(captainId = "captain-1"))
        launch(store)
        openTrips()
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withText(R.string.trip_read_only_owner)).check(matches(isDisplayed()))
        onView(withText(R.string.trip_edit)).check(doesNotExist())
        onView(withText(R.string.trip_delete)).check(doesNotExist())
        onView(withId(R.id.startButton)).check(matches(not(isDisplayed())))
        onView(withContentDescription(R.string.trip_more_options)).check(doesNotExist())
    }

    @Test
    fun otherCaptainCannotAccessTrip() {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.vessels.value = listOf(vessel())
        store.trips.value = listOf(trip(captainId = "captain-other"))
        launch(store)
        openTrips()
        waitForView(withText(R.string.trip_empty_title))
    }

    @Test
    fun draftDeletionRequiresConfirmationAndTombstonesChildren() {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.vessels.value = listOf(vessel())
        store.trips.value = listOf(trip(id = "draft-1"))
        store.catches.value = listOf(
            CatchEntry(
                id = "c1", businessId = "business-1", tripId = "draft-1", species = "Sardine",
                weightGrams = 1000L, qualityGrade = null, notes = null, createdAt = 1L,
                localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.CLEAN,
                lastSyncError = null, deletedAt = null,
            ),
        )
        launch(store)
        openTrips()
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withContentDescription(R.string.trip_more_options)).perform(click())
        onView(withText(R.string.trip_delete)).perform(click())
        onView(withText(R.string.trip_delete_confirm)).perform(click())
        waitForText(context.getString(R.string.trip_empty_title))
        org.junit.Assert.assertNotNull(store.trips.value.single().deletedAt)
        org.junit.Assert.assertNotNull(store.catches.value.single().deletedAt)
    }
}
