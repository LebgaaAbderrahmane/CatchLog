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
class VesselCrudTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    private fun launch(store: com.lebgaa.catchlog.data.fake.FakeCatchLogStore) {
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun openVessels() {
        onView(withId(R.id.vesselsButton)).perform(click())
        onView(withToolbarTitle(R.string.vessels_title)).check(matches(isDisplayed()))
    }

    @Test
    fun ownerCreatesEditsAndDeletesVesselWithValidationAndRotation() {
        val store = authenticatedStore()
        launch(store)
        openVessels()
        onView(withId(R.id.addVesselButton)).perform(click())
        onView(withText(R.string.vessel_new_title)).check(matches(isDisplayed()))

        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.nameLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.nameEdit)).perform(replaceText("Amira"))
        onView(withId(R.id.registrationEdit)).perform(replaceText("DZ-1042"))
        onView(withId(R.id.notesEdit)).perform(replaceText("Primary boat"))
        scenario?.recreate()
        onView(withText(R.string.vessel_new_title)).check(matches(isDisplayed()))
        onView(withId(R.id.nameEdit)).check(matches(withText("Amira")))

        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("Amira")).check(matches(isDisplayed()))
        onView(withText("Amira")).perform(click())
        onView(withText(R.string.vessel_detail_title)).check(matches(isDisplayed()))
        onView(withText("DZ-1042")).check(matches(isDisplayed()))

        onView(withId(R.id.editButton)).perform(click())
        onView(withText(R.string.vessel_edit_title)).check(matches(isDisplayed()))
        onView(withId(R.id.nameEdit)).perform(replaceText("Amira Updated"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("Amira Updated")).check(matches(isDisplayed()))

        onView(withId(R.id.deleteButton)).perform(click())
        onView(withText(R.string.vessel_delete_confirm)).perform(click())
        onView(withText(R.string.vessels_empty_title)).check(matches(isDisplayed()))
    }

    @Test
    fun duplicateNameShowsInlineError() {
        val store = authenticatedStore()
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
                syncState = com.lebgaa.catchlog.domain.model.SyncState.CLEAN,
                lastSyncError = null,
                deletedAt = null,
            ),
        )
        launch(store)
        openVessels()
        onView(withId(R.id.addVesselButton)).perform(click())
        onView(withId(R.id.nameEdit)).perform(replaceText("amira"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_duplicate_name),
                isDescendantOfA(withId(R.id.nameLayout)),
            ),
        ).check(matches(isDisplayed()))
    }

    @Test
    fun captainSeesReadOnlyVesselDetail() {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.vessels.value = listOf(
            Vessel(
                id = "v1",
                businessId = "business-1",
                name = "Amira",
                registrationNumber = "DZ-1",
                notes = null,
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 1L,
                syncState = com.lebgaa.catchlog.domain.model.SyncState.CLEAN,
                lastSyncError = null,
                deletedAt = null,
            ),
        )
        launch(store)
        openVessels()
        onView(withId(R.id.addVesselButton)).check(matches(not(isDisplayed())))
        onView(withText("Amira")).perform(click())
        onView(withText(R.string.vessel_detail_title)).check(matches(isDisplayed()))
        onView(withId(R.id.editButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.deleteButton)).check(matches(not(isDisplayed())))
    }

    @Test
    fun referencedVesselDeleteShowsUsefulExplanation() {
        val store = authenticatedStore()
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
                syncState = com.lebgaa.catchlog.domain.model.SyncState.CLEAN,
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
                departureAt = 1000L,
                returnAt = null,
                generalArea = null,
                notes = null,
                submittedAt = null,
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 1L,
                syncState = com.lebgaa.catchlog.domain.model.SyncState.CLEAN,
                lastSyncError = null,
                deletedAt = null,
            ),
        )
        launch(store)
        openVessels()
        onView(withText("Amira")).perform(click())
        onView(withId(R.id.deleteButton)).perform(click())
        onView(withText(R.string.vessel_delete_confirm)).perform(click())
        onView(withText(R.string.vessel_error_in_use)).check(matches(isDisplayed()))
    }
}
