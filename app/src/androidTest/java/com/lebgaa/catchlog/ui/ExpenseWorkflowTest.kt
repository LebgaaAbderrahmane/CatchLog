package com.lebgaa.catchlog.ui
import androidx.test.espresso.action.ViewActions.scrollTo

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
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
import com.lebgaa.catchlog.domain.model.Expense
import com.lebgaa.catchlog.domain.model.ExpenseCategory
import com.lebgaa.catchlog.domain.model.SyncState
import com.lebgaa.catchlog.domain.model.Trip
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.model.Vessel
import com.lebgaa.catchlog.ui.main.MainActivity
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpenseWorkflowTest {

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

    private fun expense() = Expense(
        id = "e1", businessId = "business-1", tripId = "t1", category = ExpenseCategory.BAIT,
        amountMinor = 4550L, note = "Bait restock", incurredAt = 1_765_000_000_000L,
        createdAt = 1L, localUpdatedAt = 1L, remoteUpdatedAt = null, syncState = SyncState.CLEAN,
        lastSyncError = null, deletedAt = null,
    )

    private fun captainStore(status: TripStatus = TripStatus.DRAFT, expenses: List<Expense> = emptyList()) =
        authenticatedStore(UserRole.CAPTAIN).apply {
            vessels.value = listOf(vessel())
            trips.value = listOf(trip(status))
            this.expenses.value = expenses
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

    private fun openExpenses() {
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        onView(withId(R.id.expensesButton)).perform(scrollTo())
        waitForView(withId(R.id.expensesButton))
        onView(withId(R.id.expensesButton)).perform(scrollTo(), click())
        waitForView(withText(R.string.entries_expenses_title))
    }

    @Test
    fun captainCreatesEditsAndDeletesExpenseWithExactMoneyValidation() {
        launch(captainStore())
        openExpenses()
        onView(withId(R.id.addEntryButton)).perform(click())
        onView(withText(R.string.entry_expense_new_title)).check(matches(isDisplayed()))

        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_required),
                isDescendantOfA(withId(R.id.amountLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.amountEdit)).perform(replaceText("12.345"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_invalid_format),
                isDescendantOfA(withId(R.id.amountLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.amountEdit)).perform(replaceText("0"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(
            allOf(
                withText(R.string.validation_out_of_range),
                isDescendantOfA(withId(R.id.amountLayout)),
            ),
        ).check(matches(isDisplayed()))

        onView(withId(R.id.categoryDropdown)).perform(click())
        selectPopupItem(context.getString(R.string.entry_category_bait))
        onView(withId(R.id.amountEdit)).perform(replaceText("45.50"))
        onView(withId(R.id.expenseDateEdit)).perform(replaceText("2026-12-20 09:00"))
        onView(withId(R.id.expenseNoteEdit)).perform(replaceText("Bait restock"))
        scenario?.recreate()
        onView(withText(R.string.entry_expense_new_title)).check(matches(isDisplayed()))
        onView(withId(R.id.amountEdit)).check(matches(withText("45.50")))

        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("BAIT · 45.50 DZD")).check(matches(isDisplayed()))
        onView(withText("2026-12-20 09:00")).check(matches(isDisplayed()))

        onView(withText("BAIT · 45.50 DZD")).perform(click())
        onView(withText(R.string.entry_expense_edit_title)).check(matches(isDisplayed()))
        onView(withId(R.id.amountEdit)).perform(replaceText("50"))
        onView(withId(R.id.saveButton)).perform(click())
        onView(withText("BAIT · 50.00 DZD")).check(matches(isDisplayed()))

        onView(withText("BAIT · 50.00 DZD")).perform(click())
        onView(withId(R.id.deleteButton)).perform(click())
        onView(withText(R.string.entry_delete_confirm)).perform(click())
        onView(withText(R.string.entries_expenses_empty_title)).check(matches(isDisplayed()))
    }

    @Test
    fun ownerAndSubmittedExpensesAreReadOnly() {
        val ownerStore = authenticatedStore(UserRole.OWNER).apply {
            vessels.value = listOf(vessel())
            trips.value = listOf(trip())
            expenses.value = listOf(expense())
        }
        launch(ownerStore)
        openExpenses()
        onView(withText("BAIT · 45.50 DZD")).check(matches(isDisplayed()))
        onView(withId(R.id.addEntryButton)).check(matches(not(isDisplayed())))
        onView(withText("BAIT · 45.50 DZD")).perform(click())
        onView(withText(R.string.entry_read_only)).check(matches(isDisplayed()))
        onView(withId(R.id.saveButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.deleteButton)).check(matches(not(isDisplayed())))
        onView(withId(R.id.amountEdit)).check(matches(not(isEnabled())))

        scenario?.close()
        AppGraphProvider.reset()
        val submittedStore = captainStore(TripStatus.SUBMITTED, listOf(expense()))
        launch(submittedStore)
        onView(withId(R.id.tripsButton)).perform(click())
        waitForText("TR-20261220-ABC123")
        onView(withText("TR-20261220-ABC123")).perform(click())
        onView(withId(R.id.expensesButton)).perform(scrollTo())
        waitForView(withId(R.id.expensesButton))
        onView(withId(R.id.expensesButton)).perform(scrollTo(), click())
        onView(withId(R.id.addEntryButton)).check(matches(not(isDisplayed())))
        onView(withText("BAIT · 45.50 DZD")).perform(click())
        onView(withText(R.string.entry_read_only)).check(matches(isDisplayed()))
    }
}
