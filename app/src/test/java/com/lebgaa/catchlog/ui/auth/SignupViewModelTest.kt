package com.lebgaa.catchlog.ui.auth

import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.UserRole
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SignupViewModelTest {

    private fun ownerViewModel(store: FakeCatchLogStore) = SignupViewModel(
        authRepository = FakeAuthRepository(store),
        mode = SignupMode.OWNER,
        workScope = CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun ownerValidationShowsAllRequiredErrorsAndSkipsRepository() = runBlocking {
        val store = FakeCatchLogStore()
        val viewModel = ownerViewModel(store)
        viewModel.submit()

        assertEquals(ValidationCode.REQUIRED, viewModel.state.value.errors["fullName"]?.code)
        assertEquals(ValidationCode.REQUIRED, viewModel.state.value.errors["email"]?.code)
        assertEquals(ValidationCode.REQUIRED, viewModel.state.value.errors["businessName"]?.code)
        assertEquals(ValidationCode.INVALID_FORMAT, viewModel.state.value.errors["currencyCode"]?.code)
        assertNull(store.currentUserId())
    }

    @Test
    fun editingFieldClearsItsInlineError() {
        val viewModel = ownerViewModel(FakeCatchLogStore())
        viewModel.submit()
        assertNotNull(viewModel.state.value.errors["fullName"])

        viewModel.onFullNameChanged("Owner One")

        assertFalse(viewModel.state.value.errors.containsKey("fullName"))
        assertNotNull(viewModel.state.value.errors["email"])
    }

    @Test
    fun validOwnerSignupCreatesBusinessAndOwnerSession() = runBlocking {
        val store = FakeCatchLogStore()
        val viewModel = ownerViewModel(store)
        viewModel.onFullNameChanged("Owner One")
        viewModel.onEmailChanged("owner@example.test")
        viewModel.onPasswordChanged("password1")
        viewModel.onBusinessNameChanged("Business One")
        viewModel.onCurrencyChanged("dzd")
        viewModel.submit()

        assertEquals(UserRole.OWNER, store.currentRole())
        assertNotNull(store.business.value)
        assertEquals("DZD", store.business.value?.currencyCode)
        assertNull(viewModel.state.value.errors["currencyCode"])
        assertNull(viewModel.state.value.awaitingConfirmationForEmail)
    }
}
