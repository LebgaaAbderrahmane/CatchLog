package com.lebgaa.catchlog.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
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
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileAccountTest {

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

    private fun openProfile() {
        onView(withId(R.id.profileButton)).perform(click())
        onView(withText(R.string.nav_profile_title)).check(matches(isDisplayed()))
    }

    @Test
    fun ownerEditsProfileWithValidationRotationAndCacheUpdate() {
        launch(authenticatedStore())
        openProfile()
        onView(withId(R.id.editProfileButton)).perform(click())
        onView(withText(R.string.profile_edit_title)).check(matches(isDisplayed()))

        onView(withId(R.id.fullNameEdit)).perform(replaceText("   "))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.fullNameLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.fullNameEdit)).perform(replaceText("Updated Owner"))
        onView(withId(R.id.phoneEdit)).perform(replaceText("+213555000222"))
        scenario?.recreate()
        onView(withText(R.string.profile_edit_title)).check(matches(isDisplayed()))
        onView(withId(R.id.fullNameEdit)).check(matches(withText("Updated Owner")))

        onView(withId(R.id.saveButton)).perform(click())
        onView(withText(R.string.profile_saved)).check(matches(isDisplayed()))
        pressBack()
        onView(withId(R.id.profileName)).check(matches(withText("Updated Owner")))
    }

    @Test
    fun passwordMismatchShowsErrorAndValidChangeSucceeds() {
        launch(authenticatedStore())
        openProfile()
        onView(withId(R.id.changePasswordButton)).perform(click())
        onView(withText(R.string.profile_password_title)).check(matches(isDisplayed()))

        onView(withId(R.id.currentPasswordEdit)).perform(replaceText("password1"))
        onView(withId(R.id.newPasswordEdit)).perform(replaceText("newpassword1"))
        onView(withId(R.id.confirmPasswordEdit)).perform(replaceText("different1"))
        onView(withId(R.id.changePasswordButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_password_mismatch),
                isDescendantOfA(withId(R.id.confirmPasswordLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.confirmPasswordEdit)).perform(replaceText("newpassword1"))
        onView(withId(R.id.changePasswordButton)).perform(click())
        onView(withText(R.string.profile_password_changed)).check(matches(isDisplayed()))
    }

    @Test
    fun offlinePasswordChangePreservesInputAndShowsNetworkError() {
        val store = authenticatedStore()
        launch(store)
        openProfile()
        onView(withId(R.id.changePasswordButton)).perform(click())
        store.isOnline = false
        onView(withId(R.id.currentPasswordEdit)).perform(replaceText("password1"))
        onView(withId(R.id.newPasswordEdit)).perform(replaceText("newpassword1"))
        onView(withId(R.id.confirmPasswordEdit)).perform(replaceText("newpassword1"))
        onView(withId(R.id.changePasswordButton)).perform(click())

        onView(withText(R.string.auth_error_network_required)).check(matches(isDisplayed()))
        onView(withId(R.id.newPasswordEdit)).check(matches(withText("newpassword1")))
    }
}
