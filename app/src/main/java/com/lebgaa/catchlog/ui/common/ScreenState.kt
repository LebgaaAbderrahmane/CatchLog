package com.lebgaa.catchlog.ui.common

import androidx.annotation.StringRes

/**
 * Standard screen-level state for loading, content, empty, error, and offline presentations.
 * Errors carry only string resources so raw exception text never reaches the UI.
 */
sealed interface ScreenState<out T> {
    data object Loading : ScreenState<Nothing>
    data class Content<T>(val data: T) : ScreenState<T>
    data object Empty : ScreenState<Nothing>
    data object Offline : ScreenState<Nothing>
    data class Error(@param:StringRes val messageRes: Int) : ScreenState<Nothing>
}
