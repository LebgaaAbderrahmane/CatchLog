package com.lebgaa.catchlog.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LauncherUiState(
    val supabaseConfigured: Boolean,
)

/**
 * Minimal ViewModel used by the CL-007 launcher path. It keeps configuration mapping out of the
 * Fragment so later authenticated flows can use the same lifecycle/state pattern.
 */
class LauncherViewModel(
    supabaseConfigured: Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(LauncherUiState(supabaseConfigured))
    val state: StateFlow<LauncherUiState> = _state.asStateFlow()

    companion object {
        fun factory(supabaseConfigured: Boolean): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(LauncherViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return LauncherViewModel(supabaseConfigured) as T
                }
            }
    }
}
