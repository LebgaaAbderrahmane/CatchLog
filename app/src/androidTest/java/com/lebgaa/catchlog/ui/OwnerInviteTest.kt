package com.lebgaa.catchlog.ui

import androidx.test.core.app.ActivityScenario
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
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OwnerInviteTest {

    private var scenario: ActivityScenario<MainActivity>? = null
    private lateinit var store: FakeCatchLogStore

    private fun launch(store: FakeCatchLogStore) {
        this.store = store
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    @Test
    fun ownerGeneratesCopiesAndRetainsInviteWhenOffline() {
        launch(authenticatedStore())
        onView(withId(R.id.inviteCaptainButton)).check(matches(isDisplayed()))
        onView(withId(R.id.inviteCaptainButton)).perform(click())
        onView(withText(R.string.invite_title)).check(matches(isDisplayed()))

        onView(withId(R.id.generateButton)).perform(click())
        onView(withId(R.id.inviteResultContainer)).check(matches(isDisplayed()))
        onView(withId(R.id.inviteCode)).check(matches(isDisplayed()))
        onView(withId(R.id.copyButton)).perform(click())
        onView(withText(R.string.invite_copied)).check(matches(isDisplayed()))

        store.isOnline = false
        onView(withId(R.id.generateButton)).perform(click())
        onView(withText(R.string.invite_error_offline)).check(matches(isDisplayed()))
        onView(withId(R.id.inviteCode)).check(matches(isDisplayed()))
    }

    @Test
    fun captainLandingDoesNotOfferOwnerInviteCreation() {
        launch(authenticatedStore(UserRole.CAPTAIN))
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_captain_landing_title))).check(matches(isDisplayed()))
        onView(withId(R.id.inviteCaptainButton)).check(matches(not(isDisplayed())))
    }
}
