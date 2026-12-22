package com.lebgaa.catchlog.ui
import android.content.Context
import androidx.test.espresso.action.ViewActions.scrollTo

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.textfield.TextInputLayout
import com.lebgaa.catchlog.AppGraphProvider
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.CatchEntry
import com.lebgaa.catchlog.domain.model.Sale
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaleWorkflowTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun vessel() = Vessel(
        id = "v1", businessId = "business-1", name = "Amira", registrationNumber = null, notes = null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun trip(status: TripStatus = TripStatus.DRAFT) = Trip(
        id = "t1", businessId = "business-1", tripReference = "TR-20261220-ABC123", vesselId = "v1",
        captainId = "captain-1", captainNameSnapshot = "Captain One", status = status,
        departureAt = 1_765_000_000_000L, returnAt = null, generalArea = "North Bank", notes = null,
        submittedAt = if (status == TripStatus.SUBMITTED) 1_765_100_000_000L else null,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = 1L, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun sale() = Sale(
        id = "s1", businessId = "business-1", tripId = "t1", species = "Mackerel",
        weightGrams = 2000L, buyerName = "Fresh Fish Co.", totalAmountMinor = 15050L,
        soldAt = 1_765_000_000_000L, createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = null,
        syncState = SyncState.CLEAN, lastSyncError = null, deletedAt = null,
    )

    private fun catchEntry(species: String) = CatchEntry(
        id = "c-${species.lowercase().replace(' ', '-')}", businessId = "business-1", tripId = "t1",
        species = species, weightGrams = 1000L, qualityGrade = null, notes = null, createdAt = 1L,
        localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun captainStore(
        status: TripStatus = TripStatus.DRAFT,
        sales: List<Sale> = emptyList(),
        catches: List<CatchEntry> = emptyList(),
    ) = authenticatedStore(UserRole.CAPTAIN).apply {
        vessels.value = listOf(vessel())
        trips.value = listOf(trip(status))
        this.catches.value = catches
        this.sales.value = sales
    }

    private fun launch(store: FakeCatchLogStore) {
        installTestContainer(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario?.close()
        AppGraphProvider.reset()
    }

    private fun openSales() {
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withText(R.string.trip_tab_sales)).perform(scrollTo(), click())
        waitForView(withId(R.id.tabEntriesContent))
    }

    @Test
    fun captainCreatesEditsAndDeletesSaleWithValidationAndRotation() {
        launch(
            captainStore(
                catches = listOf(catchEntry("Mackerel"), catchEntry("Sardine")),
            ),
        )
        openSales()
        onView(withId(R.id.detailAddEntryButton)).perform(click())
        onView(withText(R.string.entry_sale_new_title)).check(matches(isDisplayed()))

        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.saleSpeciesLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.saleSpeciesDropdown)).perform(click())
        onView(withText("Tuna")).inRoot(isPlatformPopup()).check(doesNotExist())
        onView(withText("Mackerel")).inRoot(isPlatformPopup()).check(matches(isDisplayed()))
        selectPopupItem("Mackerel")
        onView(withId(R.id.saleSpeciesDropdown)).check(matches(withText("Mackerel")))
        scenario?.onActivity { activity ->
            val layout = activity.findViewById<TextInputLayout>(R.id.saleSpeciesLayout)
            assertNotNull(layout.startIconDrawable)
        }
        onView(withId(R.id.saleWeightEdit)).perform(replaceText("2000"))
        onView(withId(R.id.saleAmountEdit)).perform(replaceText("150.555"))
        onView(withId(R.id.saleDateEdit)).perform(replaceText("2026-12-20 11:30"))
        onView(withId(R.id.saleBuyerEdit)).perform(replaceText("Fresh Fish Co."))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_invalid_format),
                isDescendantOfA(withId(R.id.saleAmountLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.saleAmountEdit)).perform(replaceText("150.50"))
        scenario?.recreate()
        onView(withText(R.string.entry_sale_new_title)).check(matches(isDisplayed()))
        onView(withId(R.id.saleBuyerEdit)).check(matches(withText("Fresh Fish Co.")))

        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("Mackerel · 150.50 DZD")).check(matches(isDisplayed()))
        onView(withText("2 kg · 2026-12-20 11:30")).check(matches(isDisplayed()))

        onView(withText("Mackerel · 150.50 DZD")).perform(click())
        onView(withText(R.string.entry_sale_edit_title)).check(matches(isDisplayed()))
        onView(withId(R.id.saleSpeciesDropdown)).check(matches(withText("Mackerel")))
        onView(withId(R.id.saleAmountEdit)).perform(replaceText("160"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("Mackerel · 160.00 DZD")).check(matches(isDisplayed()))

        onView(withText("Mackerel · 160.00 DZD")).perform(click())
        onView(withId(R.id.deleteButton)).perform(click())
        onView(withText(R.string.entry_delete_confirm)).perform(click())
        onView(withText(R.string.entries_sales_empty_title)).check(matches(isDisplayed()))
    }

    @Test
    fun saleSpeciesRequiresCatchAndShowsAccurateHelper() {
        launch(captainStore())
        openSales()
        onView(withId(R.id.detailAddEntryButton)).perform(click())
        waitForText(context.getString(R.string.entry_sale_species_requires_catch))
        onView(withId(R.id.saleSpeciesLayout)).check(matches(not(isEnabled())))
        onView(withId(R.id.saleSpeciesDropdown)).check(matches(not(isEnabled())))
    }

    @Test
    fun saleSpeciesWithoutMatchingCaughtSpeciesShowsUnavailableHelper() {
        launch(captainStore(catches = listOf(catchEntry("Unknown Fish"))))
        openSales()
        onView(withId(R.id.detailAddEntryButton)).perform(click())
        waitForText(context.getString(R.string.entry_sale_species_no_matching_catch))
        onView(withId(R.id.saleSpeciesLayout)).check(matches(not(isEnabled())))
        onView(withId(R.id.saleSpeciesDropdown)).check(matches(not(isEnabled())))
    }

    @Test
    fun ownerAndSubmittedSalesAreReadOnly() {
        val ownerStore = authenticatedStore(UserRole.OWNER).apply {
            vessels.value = listOf(vessel())
            trips.value = listOf(trip())
            catches.value = listOf(catchEntry("Mackerel"))
            sales.value = listOf(sale())
        }
        launch(ownerStore)
        openSales()
        onView(withText("Mackerel · 150.50 DZD")).check(matches(isDisplayed()))
        onView(withId(R.id.detailAddEntryButton)).check(matches(not(isDisplayed())))
        onView(withText("Mackerel · 150.50 DZD")).perform(click())
        onView(withText(R.string.entry_read_only)).check(matches(isDisplayed()))
        onView(withId(R.id.saveButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.deleteButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.saleAmountEdit)).check(matches(not(isEnabled())))
        onView(withId(R.id.saleSpeciesDropdown)).check(matches(not(isEnabled())))

        scenario?.close()
        AppGraphProvider.reset()
        val submittedStore = captainStore(
            TripStatus.SUBMITTED,
            listOf(sale()),
            catches = listOf(catchEntry("Mackerel")),
        )
        launch(submittedStore)
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        waitForView(withToolbarTitle(R.string.trip_detail_title))
        onView(withText(R.string.trip_tab_sales)).perform(scrollTo(), click())
        waitForView(withId(R.id.tabEntriesContent))
        onView(withId(R.id.detailAddEntryButton)).check(matches(not(isDisplayed())))
        onView(withText("Mackerel · 150.50 DZD")).perform(click())
        onView(withText(R.string.entry_read_only)).check(matches(isDisplayed()))
    }
}
