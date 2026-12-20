package com.lebgaa.catchlog.ui.main

import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.ui.installTestContainer
import org.hamcrest.Matcher
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        installTestContainer(FakeCatchLogStore())
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    @Test
    fun launcherDisplaysLoginScreen() {
        waitForView(withId(R.id.loginButton))
        onView(withId(R.id.toolbar)).check(matches(isDisplayed()))
        onView(withId(R.id.loginButton)).check(matches(withText(R.string.auth_login_submit)))
    }

    private fun waitForView(matcher: Matcher<View>) {
        val deadline = System.currentTimeMillis() + 4_000L
        while (System.currentTimeMillis() < deadline) {
            try {
                onView(matcher).check(matches(isDisplayed()))
                return
            } catch (_: Throwable) {
                Thread.sleep(50L)
            }
        }
        throw AssertionError("Timed out waiting for login destination")
    }
}
