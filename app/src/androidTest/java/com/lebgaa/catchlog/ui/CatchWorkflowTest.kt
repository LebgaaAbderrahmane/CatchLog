package com.lebgaa.catchlog.ui
import androidx.test.espresso.action.ViewActions.scrollTo

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.textfield.TextInputLayout
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatchWorkflowTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun vessel() = Vessel(
        id = "v1", businessId = "business-1", name = "Amira", registrationNumber = null, notes = null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun trip(status: TripStatus = TripStatus.DRAFT, captainId: String = "captain-1") = Trip(
        id = "t1", businessId = "business-1", tripReference = "TR-20261220-ABC123", vesselId = "v1",
        captainId = captainId, captainNameSnapshot = "Captain One", status = status,
        departureAt = 1_765_000_000_000L, returnAt = null, generalArea = "North Bank", notes = null,
        submittedAt = if (status == TripStatus.SUBMITTED) 1_765_100_000_000L else null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun catchEntry() = CatchEntry(
        id = "c1", businessId = "business-1", tripId = "t1", species = "Sardine",
        weightGrams = 1500L, qualityGrade = "A", notes = "Fresh", createdAt = 1L,
        localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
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

    private fun openCatches() {
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withText(R.string.trip_tab_catches)).perform(scrollTo(), click())
        waitForView(withId(R.id.tabEntriesContent))
    }

    private fun captainStore(status: TripStatus = TripStatus.DRAFT, catches: List<CatchEntry> = emptyList()): FakeCatchLogStore =
        authenticatedStore(UserRole.CAPTAIN).apply {
            vessels.value = listOf(vessel())
            trips.value = listOf(trip(status))
            this.catches.value = catches
        }

    @Test
    fun captainCreatesEditsAndDeletesCatchWithValidationAndRotation() {
        launch(captainStore())
        openCatches()
        onView(withId(R.id.detailAddEntryButton)).perform(click())
        onView(withText(R.string.entry_catch_new_title)).check(matches(isDisplayed()))

        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.speciesLayout)),
            ),
        ).check(matches(isDisplayed()))
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.weightLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.speciesDropdown)).perform(click())
        selectPopupItem("Anchovy")
        onView(withId(R.id.speciesDropdown)).check(matches(withText("Anchovy")))
        scenario?.onActivity { activity ->
            val layout = activity.findViewById<TextInputLayout>(R.id.speciesLayout)
            assertNotNull(layout.startIconDrawable)
        }
        onView(withId(R.id.weightEdit)).perform(replaceText("12.5"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_invalid_format),
                isDescendantOfA(withId(R.id.weightLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.weightEdit)).perform(replaceText("1500"))
        onView(withId(R.id.qualityEdit)).perform(replaceText("A"))
        scenario?.recreate()
        onView(withText(R.string.entry_catch_new_title)).check(matches(isDisplayed()))
        onView(withId(R.id.speciesDropdown)).check(matches(withText("Anchovy")))
        onView(withId(R.id.weightEdit)).check(matches(withText("1500")))

        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("Anchovy")).check(matches(isDisplayed()))
        onView(withText("1.5 kg · A")).check(matches(isDisplayed()))
        onView(withText("Anchovy")).perform(click())
        onView(withText(R.string.entry_catch_edit_title)).check(matches(isDisplayed()))
        onView(withId(R.id.weightEdit)).perform(replaceText("2500"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("2.5 kg · A")).check(matches(isDisplayed()))

        onView(withText("Anchovy")).perform(click())
        onView(withId(R.id.deleteButton)).perform(click())
        onView(withText(R.string.entry_delete_confirm)).perform(click())
        onView(withText(R.string.entries_catches_empty_title)).check(matches(isDisplayed()))
    }

    @Test
    fun ownerReadsCatchWithoutMutationControls() {
        val store = authenticatedStore(UserRole.OWNER).apply {
            vessels.value = listOf(vessel())
            trips.value = listOf(trip())
            catches.value = listOf(catchEntry())
        }
        launch(store)
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withText(R.string.trip_tab_catches)).perform(scrollTo(), click())
        waitForView(withId(R.id.tabEntriesContent))
        onView(withText("Sardine")).check(matches(isDisplayed()))
        onView(withId(R.id.detailAddEntryButton)).check(matches(not(isDisplayed())))
        onView(withText("Sardine")).perform(click())
        onView(withText(R.string.entry_read_only)).check(matches(isDisplayed()))
        onView(withId(R.id.saveButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.deleteButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.speciesLayout)).check(matches(not(isEnabled())))
        onView(withId(R.id.speciesDropdown)).check(matches(not(isEnabled())))
    }

    @Test
    fun submittedTripCatchesAreReadOnly() {
        val store = captainStore(TripStatus.SUBMITTED, listOf(catchEntry()))
        launch(store)
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withText(R.string.trip_tab_catches)).perform(scrollTo(), click())
        waitForView(withId(R.id.tabEntriesContent))
        onView(withText("Sardine")).check(matches(isDisplayed()))
        onView(withId(R.id.detailAddEntryButton)).check(matches(not(isDisplayed())))
        onView(withText("Sardine")).perform(click())
        onView(withText(R.string.entry_read_only)).check(matches(isDisplayed()))
        onView(withId(R.id.saveButton)).check(matches(not(isDisplayed())))
    }
}
