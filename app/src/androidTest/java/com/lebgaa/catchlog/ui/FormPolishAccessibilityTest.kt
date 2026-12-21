package com.lebgaa.catchlog.ui
import androidx.test.espresso.action.ViewActions.scrollTo

import android.content.Context
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.pressImeActionButton
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasFocus
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.containsString
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FormPolishAccessibilityTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun launch(store: FakeCatchLogStore) {
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @Test
    fun emptyLoginFocusesFirstInvalidFieldAndPasswordIsExcludedFromViewSavedState() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.loginButton)).perform(click())
        waitForView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.emailLayout)),
            ),
        )
        onView(withId(R.id.emailEdit)).check(matches(hasFocus()))
        scenario?.onActivity { activity ->
            val email = activity.findViewById<EditText>(R.id.emailEdit)
            val password = activity.findViewById<EditText>(R.id.passwordEdit)
            assertTrue(email.isSaveEnabled)
            assertFalse(password.isSaveEnabled)
        }
    }

    @Test
    fun emptyOwnerSignupFocusesFullNameAndProtectsPasswordFromSavedState() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.createOwnerButton)).perform(click())
        waitForView(withText(R.string.auth_signup_owner_title))
        onView(withId(R.id.submitButton)).perform(scrollTo(), click())
        waitForView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.fullNameLayout)),
            ),
        )
        onView(withId(R.id.fullNameEdit)).check(matches(hasFocus()))
        scenario?.onActivity { activity ->
            val password = activity.findViewById<EditText>(R.id.passwordEdit)
            assertFalse(password.isSaveEnabled)
        }
    }

    @Test
    fun keyboardNextAndDoneOperateLoginForm() {
        val store = FakeCatchLogStore()
        launch(store)
        onView(withId(R.id.emailEdit)).perform(replaceText("owner@example.test"))
        onView(withId(R.id.emailEdit)).perform(pressImeActionButton())
        onView(withId(R.id.passwordEdit)).check(matches(hasFocus()))

        onView(withId(R.id.passwordEdit)).perform(replaceText("password1"))
        onView(withId(R.id.passwordEdit)).perform(pressImeActionButton())
        waitForView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title)))
        assertTrue(store.session.value is SessionState.Authenticated)
    }

    @Test
    fun passwordSurvivesRotationThroughViewModelWithoutBeingSaveEnabled() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.joinCaptainButton)).perform(click())
        waitForView(withText(R.string.auth_signup_captain_title))
        onView(withId(R.id.fullNameEdit)).perform(replaceText("Captain One"))
        onView(withId(R.id.passwordEdit)).perform(replaceText("password1"))
        scenario?.recreate()
        waitForView(withText(R.string.auth_signup_captain_title))
        onView(withId(R.id.fullNameEdit)).check(matches(withText("Captain One")))
        onView(withId(R.id.passwordEdit)).check(matches(withText("password1")))
        scenario?.onActivity { activity ->
            val password = activity.findViewById<EditText>(R.id.passwordEdit)
            assertFalse(password.isSaveEnabled)
        }
    }

    @Test
    fun listItemsExposeSingleMeaningfulAccessibilityDescriptions() {
        val store = authenticatedStore(UserRole.OWNER).apply {
            vessels.value = listOf(
                Vessel(
                    id = "v1",
                    businessId = "business-1",
                    name = "Amira",
                    registrationNumber = "DZ-1",
                    notes = null,
                    createdAt = 1L,
                    localUpdatedAt = 1L,
                    remoteUpdatedAt = 1L,
                    syncState = SyncState.CLEAN,
                    lastSyncError = null,
                    deletedAt = null,
                ),
            )
            trips.value = listOf(
                Trip(
                    id = "t1",
                    businessId = "business-1",
                    tripReference = "TR-20261220-ABC123",
                    vesselId = "v1",
                    captainId = "captain-1",
                    captainNameSnapshot = "Captain One",
                    status = TripStatus.DRAFT,
                    departureAt = 1_765_000_000_000L,
                    returnAt = null,
                    generalArea = "North Bank",
                    notes = null,
                    submittedAt = null,
                    createdAt = 1L,
                    localUpdatedAt = 1L,
                    remoteUpdatedAt = 1L,
                    syncState = SyncState.CLEAN,
                    lastSyncError = null,
                    deletedAt = null,
                ),
            )
        }
        launch(store)

        onView(withId(R.id.tripsButton)).perform(click())
        waitForView(withContentDescription(containsString("Trip TR-20261220-ABC123, Draft")))
        onView(withContentDescription(containsString("Trip TR-20261220-ABC123, Draft")))
            .check(matches(isDisplayed()))

        scenario?.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForView(withId(R.id.vesselsButton))
        onView(withId(R.id.vesselsButton)).perform(click())
        waitForView(withContentDescription("Vessel Amira, registration DZ-1"))
        onView(withContentDescription("Vessel Amira, registration DZ-1"))
            .check(matches(isDisplayed()))
    }

    @Test
    fun vesselListUsesDistinctEmptyExplanation() {
        val store = authenticatedStore(UserRole.OWNER).apply { vessels.value = emptyList() }
        launch(store)
        onView(withId(R.id.vesselsButton)).perform(click())
        waitForView(withText(R.string.vessels_empty_title))
        onView(withText(R.string.vessels_empty_message)).check(matches(isDisplayed()))
    }
}
