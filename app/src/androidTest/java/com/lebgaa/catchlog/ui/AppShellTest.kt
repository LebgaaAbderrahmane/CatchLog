package com.lebgaa.catchlog.ui
import androidx.test.espresso.action.ViewActions.scrollTo

import androidx.navigation.fragment.NavHostFragment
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
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppShellTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        val store = authenticatedStore()
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    @Test
    fun authenticatedOwnerSeesOwnerLandingAndCanNavigateProfileAndSync() {
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title))).check(matches(isDisplayed()))

        onView(withId(R.id.profileButton)).perform(click())
        onView(withToolbarTitle(R.string.nav_profile_title)).check(matches(isDisplayed()))
        androidx.test.espresso.Espresso.pressBack()
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title))).check(matches(isDisplayed()))

        onView(withId(R.id.profileButton)).perform(click())
        onView(withToolbarTitle(R.string.nav_profile_title)).check(matches(isDisplayed()))
        onView(withId(R.id.syncButton)).perform(scrollTo(), click())
        onView(withToolbarTitle(R.string.nav_sync_title)).check(matches(isDisplayed()))
        onView(withId(R.id.syncNowButton)).check(matches(isDisplayed()))
        onView(withText(R.string.sync_state_not_synced)).check(matches(isDisplayed()))
        androidx.test.espresso.Espresso.pressBack()
        onView(withToolbarTitle(R.string.nav_profile_title)).check(matches(isDisplayed()))
        androidx.test.espresso.Espresso.pressBack()
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title))).check(matches(isDisplayed()))
    }

    @Test
    fun sessionRouteRestoresOwnerLanding() {
        scenario?.onActivity { activity ->
            val navHost = activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            assertEquals(R.id.mainPlaceholderFragment, navHost.navController.currentDestination?.id)
            assertEquals(
                null,
                navHost.navController.previousBackStackEntry,
            )
        }
    }

    @Test
    fun currentDestinationSurvivesRotation() {
        onView(withId(R.id.profileButton)).perform(click())
        onView(withToolbarTitle(R.string.nav_profile_title)).check(matches(isDisplayed()))
        onView(withId(R.id.syncButton)).perform(scrollTo(), click())
        onView(withToolbarTitle(R.string.nav_sync_title)).check(matches(isDisplayed()))

        scenario?.recreate()

        onView(withToolbarTitle(R.string.nav_sync_title)).check(matches(isDisplayed()))
        onView(withId(R.id.syncNowButton)).check(matches(isDisplayed()))
    }
}
