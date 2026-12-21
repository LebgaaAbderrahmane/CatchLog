package com.lebgaa.catchlog.ui
import androidx.test.espresso.action.ViewActions.scrollTo

import androidx.navigation.fragment.NavHostFragment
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
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthFlowTest {

    private lateinit var store: FakeCatchLogStore
    private var pending = TestPendingChangesRepository(0)
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun launch(store: FakeCatchLogStore, pendingCount: Int = 0) {
        this.store = store
        pending = TestPendingChangesRepository(pendingCount)
        installTestContainer(store, pending)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    @Test
    fun invalidLoginShowsInlineAndScreenErrorsThenKeepsInput() {
        launch(FakeCatchLogStore())
        onView(allOf(isDescendantOfA(withId(R.id.toolbar)), withText(R.string.auth_login_title))).check(matches(isDisplayed()))

        onView(withId(R.id.loginButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.emailLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.emailEdit)).perform(replaceText("wrong@example.com"))
        onView(withId(R.id.passwordEdit)).perform(replaceText("password1"))
        onView(withId(R.id.loginButton)).perform(click())

        onView(withText(R.string.auth_error_invalid_credentials)).check(matches(isDisplayed()))
        onView(withText("wrong@example.com")).check(matches(isDisplayed()))
        assertEquals(SessionState.Unauthenticated, store.session.value)
    }

    @Test
    fun ownerSignupRoutesToOwnerLandingAndLogoutReturnsToRootAuth() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.createOwnerButton)).perform(click())
        onView(withText(R.string.auth_signup_owner_title)).check(matches(isDisplayed()))

        onView(withId(R.id.fullNameEdit)).perform(replaceText("Owner One"))
        onView(withId(R.id.emailEdit)).perform(replaceText("owner@example.test"))
        onView(withId(R.id.passwordEdit)).perform(replaceText("password1"))
        onView(withId(R.id.businessNameEdit)).perform(replaceText("Business One"))
        onView(withId(R.id.currencyEdit)).perform(scrollTo(), click())
        selectPopupItem("DZD")
        onView(withId(R.id.submitButton)).perform(scrollTo(), click())

        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title))).check(matches(isDisplayed()))
        assertTrue(store.session.value is SessionState.Authenticated)

        onView(withId(R.id.profileButton)).perform(click())
        onView(withToolbarTitle(R.string.nav_profile_title)).check(matches(isDisplayed()))
        onView(withId(R.id.logoutButton)).perform(click())
        onView(allOf(isDescendantOfA(withId(R.id.toolbar)), withText(R.string.auth_login_title))).check(matches(isDisplayed()))

        scenario?.onActivity { activity ->
            val navHost = activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            assertEquals(R.id.loginFragment, navHost.navController.currentDestination?.id)
            assertEquals(null, navHost.navController.previousBackStackEntry)
        }
        assertEquals(SessionState.Unauthenticated, store.session.value)
    }

    @Test
    fun captainSignupRejectsInvalidInviteAndJoinsWithValidCode() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.joinCaptainButton)).perform(click())
        onView(withText(R.string.auth_signup_captain_title)).check(matches(isDisplayed()))

        onView(withId(R.id.fullNameEdit)).perform(replaceText("Captain One"))
        onView(withId(R.id.emailEdit)).perform(replaceText("captain@example.test"))
        onView(withId(R.id.passwordEdit)).perform(replaceText("password1"))
        onView(withId(R.id.inviteCodeEdit)).perform(replaceText("BAD-CODE"))
        onView(withId(R.id.submitButton)).perform(scrollTo(), click())

        onView(
            allOf(
                withText(R.string.validation_invalid_invite),
                isDescendantOfA(withId(R.id.inviteCodeLayout)),
            ),
        ).check(matches(isDisplayed()))
        assertEquals(SessionState.Unauthenticated, store.session.value)

        onView(withId(R.id.inviteCodeEdit)).perform(replaceText("INV-DEMO1234"))
        onView(withId(R.id.submitButton)).perform(scrollTo(), click())
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_captain_landing_title))).check(matches(isDisplayed()))
        assertTrue(store.session.value is SessionState.Authenticated)
        assertEquals("CAPTAIN", store.currentRole()?.name)
    }

    @Test
    fun signupFormSurvivesRotationWithInviteCode() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.joinCaptainButton)).perform(click())
        onView(withId(R.id.fullNameEdit)).perform(replaceText("Captain One"))
        onView(withId(R.id.inviteCodeEdit)).perform(replaceText("INV-DEMO1234"))

        scenario?.recreate()

        onView(withText(R.string.auth_signup_captain_title)).check(matches(isDisplayed()))
        onView(withId(R.id.fullNameEdit)).check(matches(withText("Captain One")))
        onView(withId(R.id.inviteCodeEdit)).check(matches(withText("INV-DEMO1234")))
    }

    @Test
    fun logoutWithPendingChangesRequiresWarningAndCancelKeepsSession() {
        launch(authenticatedStore(), pendingCount = 2)
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title))).check(matches(isDisplayed()))
        onView(withId(R.id.profileButton)).perform(click())
        onView(withId(R.id.logoutButton)).perform(click())

        onView(withText(R.string.profile_logout_pending_title)).check(matches(isDisplayed()))
        onView(withText(R.string.action_cancel)).perform(click())
        onView(withToolbarTitle(R.string.nav_profile_title)).check(matches(isDisplayed()))
        assertTrue(store.session.value is SessionState.Authenticated)

        onView(withId(R.id.logoutButton)).perform(click())
        onView(withText(R.string.profile_logout_confirm)).perform(click())
        onView(allOf(isDescendantOfA(withId(R.id.toolbar)), withText(R.string.auth_login_title))).check(matches(isDisplayed()))
        assertEquals(SessionState.Unauthenticated, store.session.value)
    }

    @Test
    fun loginFormSurvivesRotation() {
        launch(FakeCatchLogStore())
        onView(withId(R.id.emailEdit)).perform(replaceText("owner@example.test"))
        onView(withId(R.id.passwordEdit)).perform(replaceText("password1"))

        scenario?.recreate()

        onView(allOf(isDescendantOfA(withId(R.id.toolbar)), withText(R.string.auth_login_title))).check(matches(isDisplayed()))
        onView(withId(R.id.emailEdit)).check(matches(withText("owner@example.test")))
        onView(withId(R.id.passwordEdit)).check(matches(withText("password1")))
    }

    @Test
    fun authenticatedSessionRestoresDirectlyToLanding() {
        launch(authenticatedStore())
        onView(allOf(withId(R.id.landingTitle), withText(R.string.nav_owner_landing_title))).check(matches(isDisplayed()))
        scenario?.onActivity { activity ->
            val navHost = activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            assertEquals(R.id.mainPlaceholderFragment, navHost.navController.currentDestination?.id)
        }
    }

    @Test
    fun authenticatedProfileWithoutMembershipRoutesToSetup() {
        val store = FakeCatchLogStore(
            initialSession = SessionState.Authenticated("owner-1", "owner@example.test"),
        )
        launch(store)
        onView(withText(R.string.nav_business_setup_title)).check(matches(isDisplayed()))
    }
}
