package com.lebgaa.catchlog.ui

import android.os.SystemClock
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.annotation.StringRes
import org.hamcrest.Matchers.allOf
import androidx.test.espresso.matcher.ViewMatchers.withText
import org.hamcrest.Matcher
import android.view.View

/** Polling helpers for async Flow/Room updates that Espresso idling does not track. */
fun waitForView(matcher: Matcher<View>, timeoutMillis: Long = 5_000L) {
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    while (SystemClock.uptimeMillis() < deadline) {
        try {
            onView(matcher).check(matches(isDisplayed()))
            return
        } catch (_: Throwable) {
            SystemClock.sleep(50L)
        }
    }
    onView(matcher).check(matches(isDisplayed()))
}

fun waitForText(text: String, timeoutMillis: Long = 5_000L) {
    waitForView(withText(text), timeoutMillis)
}

fun waitForTextGone(text: String, timeoutMillis: Long = 5_000L) {
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    while (SystemClock.uptimeMillis() < deadline) {
        try {
            onView(withText(text)).check(doesNotExist())
            return
        } catch (_: Throwable) {
            SystemClock.sleep(50L)
        }
    }
    onView(withText(text)).check(doesNotExist())
}

/** Click an item in an ExposedDropdownMenu / AutoCompleteTextView popup window. */
fun selectPopupItem(text: String, timeoutMillis: Long = 5_000L) {
    val deadline = SystemClock.uptimeMillis() + timeoutMillis
    while (SystemClock.uptimeMillis() < deadline) {
        try {
            onView(withText(text)).inRoot(isPlatformPopup()).perform(click())
            return
        } catch (_: Throwable) {
            SystemClock.sleep(50L)
        }
    }
    onView(withText(text)).inRoot(isPlatformPopup()).perform(click())
}

/** Matches only the page toolbar title, avoiding duplicates such as bottom-nav labels. */
fun withToolbarTitle(@StringRes textRes: Int): Matcher<View> =
    allOf(withText(textRes), androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA(withId(com.lebgaa.catchlog.R.id.toolbar)))
