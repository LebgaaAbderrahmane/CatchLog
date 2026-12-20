package com.lebgaa.catchlog.ui

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.ui.main.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppShellTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun ownerCanNavigateLandingProfileAndSyncWithoutBackStackLoops() {
        onView(withId(R.id.ownerLandingButton)).perform(click())
        onView(withText(R.string.nav_owner_landing_title)).check(matches(isDisplayed()))

        onView(withId(R.id.profileButton)).perform(click())
        onView(withText(R.string.nav_profile_title)).check(matches(isDisplayed()))
        pressBack()
        onView(withText(R.string.nav_owner_landing_title)).check(matches(isDisplayed()))

        onView(withId(R.id.syncButton)).perform(click())
        onView(withText(R.string.nav_sync_title)).check(matches(isDisplayed()))
        onView(withText(R.string.state_offline)).check(matches(isDisplayed()))
        onView(withId(R.id.state_action)).perform(click())
        onView(withText(R.string.nav_sync_retry_message)).check(matches(isDisplayed()))
        pressBack()
        onView(withText(R.string.nav_owner_landing_title)).check(matches(isDisplayed()))
        pressBack()
        onView(withText(R.string.nav_auth_title)).check(matches(isDisplayed()))
    }

    @Test
    fun captainLandingShowsCaptainRole() {
        onView(withId(R.id.captainLandingButton)).perform(click())
        onView(withText(R.string.nav_captain_landing_title)).check(matches(isDisplayed()))
        onView(withText(R.string.nav_role_label_captain)).check(matches(isDisplayed()))
        pressBack()
        onView(withText(R.string.nav_auth_title)).check(matches(isDisplayed()))
    }

    @Test
    fun businessSetupRouteContinuesToLanding() {
        onView(withId(R.id.businessSetupButton)).perform(click())
        onView(withText(R.string.nav_business_setup_title)).check(matches(isDisplayed()))
        onView(withId(R.id.continueButton)).perform(click())
        onView(withText(R.string.nav_owner_landing_title)).check(matches(isDisplayed()))
    }

    @Test
    fun currentDestinationSurvivesRotation() {
        onView(withId(R.id.ownerLandingButton)).perform(click())
        onView(withId(R.id.syncButton)).perform(click())
        onView(withText(R.string.nav_sync_title)).check(matches(isDisplayed()))

        activityRule.scenario.recreate()

        onView(withText(R.string.nav_sync_title)).check(matches(isDisplayed()))
        onView(withText(R.string.state_offline)).check(matches(isDisplayed()))
    }
}
