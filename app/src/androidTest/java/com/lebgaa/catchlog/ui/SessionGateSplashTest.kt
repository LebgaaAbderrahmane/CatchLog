package com.lebgaa.catchlog.ui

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
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.ui.main.MainActivity
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionGateSplashTest {

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    @Test
    fun coldStartShowsBrandedSplashWhileSessionIsLoading() {
        val store = FakeCatchLogStore(initialSession = SessionState.Loading)
        installTestContainer(store)

        scenario = ActivityScenario.launch(MainActivity::class.java)

        onView(withId(R.id.splashLogo)).check(matches(isDisplayed()))
        onView(withId(R.id.splashTitle))
            .check(matches(withText(R.string.app_name)))
            .check(matches(isDisplayed()))
        onView(withId(R.id.splashTagline))
            .check(matches(withText(R.string.catchlog_tagline)))
            .check(matches(isDisplayed()))
        onView(withText(R.string.splash_loading)).check(matches(isDisplayed()))
    }
}
