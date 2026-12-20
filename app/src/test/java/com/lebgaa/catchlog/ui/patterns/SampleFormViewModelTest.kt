package com.lebgaa.catchlog.ui.patterns

import com.lebgaa.catchlog.domain.result.FieldError
import com.lebgaa.catchlog.domain.result.ValidationCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleFormViewModelTest {

    @Test
    fun invalidSubmitSetsInlineErrorsAndDoesNotRunOperation() = runBlocking {
        var calls = 0
        val viewModel = SampleFormViewModel(
            submitOperation = { calls += 1 },
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )

        viewModel.submit()

        assertEquals(
            mapOf(
                "name" to FieldError("name", ValidationCode.REQUIRED),
                "quantity" to FieldError("quantity", ValidationCode.REQUIRED),
                "date" to FieldError("date", ValidationCode.REQUIRED),
            ),
            viewModel.state.value.errors,
        )
        assertEquals(0, calls)
    }

    @Test
    fun editingFieldClearsOnlyItsErrorImmediately() {
        val viewModel = SampleFormViewModel(
            submitOperation = {},
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        viewModel.submit()
        assertEquals(3, viewModel.state.value.errors.size)

        viewModel.onNameChanged("Sample")

        assertFalse(viewModel.state.value.errors.containsKey("name"))
        assertTrue(viewModel.state.value.errors.containsKey("quantity"))
        assertTrue(viewModel.state.value.errors.containsKey("date"))
        assertEquals("Sample", viewModel.state.value.name)
    }

    @Test
    fun validSubmitDisablesDuplicateCallsAndEmitsOneSuccessEvent() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val viewModel = SampleFormViewModel(
            submitOperation = {
                calls += 1
                gate.await()
            },
            workScope = CoroutineScope(Dispatchers.Unconfined),
        )
        viewModel.onNameChanged("Sample")
        viewModel.onQuantityChanged("12")
        viewModel.onDateChanged("2026-12-20")

        viewModel.submit()
        assertTrue(viewModel.state.value.isSubmitting)
        viewModel.submit()
        assertEquals(1, calls)

        gate.complete(Unit)
        waitUntil { !viewModel.state.value.isSubmitting }

        val event = viewModel.events.first()
        assertEquals(SampleFormEvent.Submitted, event)
        assertEquals(1, calls)
        assertTrue(viewModel.state.value.errors.isEmpty())
    }

    private fun waitUntil(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            Thread.sleep(10)
        }
        error("Condition was not met")
    }
}
