package com.lebgaa.catchlog.ui.auth

import com.lebgaa.catchlog.data.fake.FakeAuthRepository
import com.lebgaa.catchlog.data.fake.FakeCatchLogStore
import com.lebgaa.catchlog.domain.model.SessionState
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginViewModelTest {

    @Test
    fun invalidSubmitShowsInlineErrorsAndKeepsInput() = runBlocking {
        val store = FakeCatchLogStore()
        val viewModel = LoginViewModel(
            authRepository = FakeAuthRepository(store),
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        viewModel.onEmailChanged("owner@example.test")
        viewModel.onPasswordChanged("x")
        viewModel.submit()

        assertEquals(ValidationCode.OUT_OF_RANGE, viewModel.state.value.errors["password"]?.code)
        assertEquals("owner@example.test", viewModel.state.value.email)
        assertEquals(SessionState.Unauthenticated, store.session.value)
    }

    @Test
    fun invalidCredentialsShowScreenErrorAndKeepForm() = runBlocking {
        val store = FakeCatchLogStore()
        val viewModel = LoginViewModel(
            authRepository = FakeAuthRepository(store),
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        viewModel.onEmailChanged("wrong@example.com")
        viewModel.onPasswordChanged("password1")
        viewModel.submit()

        assertNotNull(viewModel.state.value.screenErrorRes)
        assertEquals("wrong@example.com", viewModel.state.value.email)
        assertTrue(viewModel.state.value.errors.isEmpty())
        assertEquals(SessionState.Unauthenticated, store.session.value)
    }

    @Test
    fun loginSuccessCreatesFakeSessionAndClearsErrors() = runBlocking {
        val store = FakeCatchLogStore()
        val viewModel = LoginViewModel(
            authRepository = FakeAuthRepository(store),
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        viewModel.onEmailChanged("owner@example.test")
        viewModel.onPasswordChanged("password1")
        viewModel.submit()

        assertTrue(store.session.value is SessionState.Authenticated)
        assertNull(viewModel.state.value.screenErrorRes)
        assertNull(viewModel.state.value.errors["email"])
    }
}
