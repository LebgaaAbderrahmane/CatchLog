package com.lebgaa.catchlog.ui.common

import androidx.annotation.StringRes

/**
 * One-time UI event convention. Screens expose these through a Channel and collect them
 * with lifecycle-aware coroutines so rotation does not replay completed events.
 */
sealed interface UiEvent {
    data class ShowMessage(@param:StringRes val messageRes: Int) : UiEvent
}
