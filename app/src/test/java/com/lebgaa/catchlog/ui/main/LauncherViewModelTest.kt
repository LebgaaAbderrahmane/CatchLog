package com.lebgaa.catchlog.ui.main

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherViewModelTest {

    @Test
    fun stateReflectsBackendConfigurationFlag() = runBlocking {
        assertTrue(LauncherViewModel(supabaseConfigured = true).state.first().supabaseConfigured)
        assertFalse(LauncherViewModel(supabaseConfigured = false).state.first().supabaseConfigured)
    }
}
