package com.lebgaa.catchlog.ui

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SampleFormTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        installTestContainer(fakeAuth(FakeCatchLogStore()))
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun openSampleForm() {
        scenario?.onActivity { activity ->
            val navHost = activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            navHost.navController.navigate(R.id.sampleFormFragment)
        }
        onView(withText(R.string.sample_form_title)).check(matches(isDisplayed()))
    }

    @Test
    fun invalidSubmitShowsInlineErrorsAndEditingClearsThem() {
        openSampleForm()
        onView(withId(R.id.submitButton)).perform(click())

        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.nameLayout)),
            ),
        ).check(matches(isDisplayed()))
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.quantityLayout)),
            ),
        ).check(matches(isDisplayed()))
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.dateLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.nameEdit)).perform(replaceText("Sample vessel"))
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.nameLayout)),
            ),
        ).check(doesNotExist())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.quantityLayout)),
            ),
        ).check(matches(isDisplayed()))
    }

    @Test
    fun validSubmitDisablesButtonShowsSuccessOnceAndReenables() {
        openSampleForm()
        onView(withId(R.id.nameEdit)).perform(replaceText("Sample vessel"))
        onView(withId(R.id.quantityEdit)).perform(replaceText("12"))
        onView(withId(R.id.dateEdit)).perform(replaceText("2026-12-20"))

        onView(withId(R.id.submitButton)).perform(click())
        onView(withId(R.id.submitButton)).check(matches(not(isEnabled())))

        waitForText(R.string.sample_form_success)
        waitForText(R.string.sample_form_submit)
        onView(withId(R.id.submitButton)).check(matches(isEnabled()))
    }

    @Test
    fun formValuesSurviveRotation() {
        openSampleForm()
        onView(withId(R.id.nameEdit)).perform(replaceText("Sample vessel"))
        onView(withId(R.id.quantityEdit)).perform(replaceText("12"))
        onView(withId(R.id.dateEdit)).perform(replaceText("2026-12-20"))

        scenario?.recreate()

        onView(withText(R.string.sample_form_title)).check(matches(isDisplayed()))
        onView(withId(R.id.nameEdit)).check(matches(withText("Sample vessel")))
        onView(withId(R.id.quantityEdit)).check(matches(withText("12")))
        onView(withId(R.id.dateEdit)).check(matches(withText("2026-12-20")))
    }

    private fun waitForText(@StringRes textRes: Int) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withText(textRes)).check(matches(isDisplayed()))
                return
            } catch (_: Throwable) {
                SystemClock.sleep(100)
            }
        }
        fail("Timed out waiting for text resource ${textRes}")
    }
}
