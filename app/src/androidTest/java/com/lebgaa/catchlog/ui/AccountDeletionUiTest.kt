package com.lebgaa.catchlog.ui

import android.content.Context
import android.os.SystemClock
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.data.sync.MutableConnectivityMonitor
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountDeletionUiTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun launch(
        store: FakeCatchLogStore,
        pendingCount: Int = 0,
        monitor: MutableConnectivityMonitor = MutableConnectivityMonitor(true),
    ) {
        installTestContainer(
            store = store,
            pendingChangesRepository = TestPendingChangesRepository(pendingCount),
            connectivityMonitor = monitor,
        )
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun openDeleteScreen() {
        onView(withId(R.id.profileButton)).perform(click())
        waitForText(context.getString(R.string.nav_profile_title))
        onView(withId(R.id.deleteAccountButton)).perform(scrollTo(), click())
        waitForText(context.getString(R.string.delete_account_title))
    }

    @Test
    fun ownerDeletionRequiresTypedEmailWarnsAndClearsLocalStateBackToLogin() {
        val store = authenticatedStore(UserRole.OWNER)
        launch(store, pendingCount = 2)
        openDeleteScreen()

        waitForText(
            context.getString(
                R.string.delete_account_owner_warning,
                "Business One",
                "DZD",
            ),
        )
        waitForText(context.getString(R.string.delete_account_signed_in_as, "owner-1@example.test"))
        waitForText(context.getString(R.string.delete_account_pending_warning, 2))

        onView(withId(R.id.deleteAccountConfirmButton)).perform(click())
        waitForText(context.getString(R.string.delete_account_confirmation_required))

        onView(withId(R.id.confirmationEmailEdit)).perform(replaceText("wrong@example.test"))
        onView(withId(R.id.deleteAccountConfirmButton)).perform(click())
        waitForText(context.getString(R.string.delete_account_email_mismatch))
        assertTrue(store.session.value is SessionState.Authenticated)

        onView(withId(R.id.confirmationEmailEdit)).perform(replaceText("OWNER-1@example.test"))
        onView(withId(R.id.deleteAccountConfirmButton)).perform(click())
        waitForId(R.id.loginButton)

        waitUntil { store.session.value is SessionState.Unauthenticated }
        assertNull(store.profile.value)
        assertNull(store.business.value)
        scenario?.onActivity { activity ->
            val navHost = activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            assertEquals(R.id.loginFragment, navHost.navController.currentDestination?.id)
            assertNull(navHost.navController.previousBackStackEntry)
        }
    }

    @Test
    fun captainWithOpenTripShowsSafeBlockedMessageAndKeepsAccount() {
        val store = authenticatedStore(UserRole.CAPTAIN)
        store.trips.value = listOf(
            Trip(
                id = "trip-open",
                businessId = "business-1",
                tripReference = "TR-20261220-ABC123",
                vesselId = "vessel-1",
                captainId = "captain-1",
                captainNameSnapshot = "Captain One",
                status = TripStatus.DRAFT,
                departureAt = 1_000L,
                returnAt = null,
                generalArea = null,
                notes = null,
                submittedAt = null,
                createdAt = 1L,
                localUpdatedAt = 1L,
                remoteUpdatedAt = 1L,
                syncState = SyncState.PENDING,
                lastSyncError = null,
                deletedAt = null,
            ),
        )
        launch(store)
        openDeleteScreen()

        waitForText(context.getString(R.string.delete_account_captain_warning))
        onView(withId(R.id.confirmationEmailEdit)).perform(replaceText("captain-1@example.test"))
        onView(withId(R.id.deleteAccountConfirmButton)).perform(click())
        waitForText(context.getString(R.string.delete_account_blocked_open_trips))

        assertTrue(store.session.value is SessionState.Authenticated)
        assertEquals(1, store.trips.value.size)
    }

    @Test
    fun offlineDeleteScreenDisablesConfirmationAndShowsNotice() {
        val store = authenticatedStore(UserRole.OWNER)
        val monitor = MutableConnectivityMonitor(false)
        launch(store, pendingCount = 1, monitor = monitor)
        openDeleteScreen()

        waitForText(context.getString(R.string.delete_account_offline_notice))
        waitForText(context.getString(R.string.delete_account_pending_warning, 1))
        onView(withId(R.id.deleteAccountConfirmButton)).check(matches(not(isEnabled())))
        assertTrue(store.session.value is SessionState.Authenticated)
    }

    private fun waitForId(id: Int) {
        waitUntil {
            try {
                onView(withId(id)).check(matches(isDisplayed()))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun waitForText(text: String) {
        waitUntil {
            try {
                onView(withText(text)).check(matches(isDisplayed()))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(50)
        }
        throw AssertionError("Timed out waiting for condition")
    }
}
