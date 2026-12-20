package com.lebgaa.catchlog.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.ViewScreenStateBinding

/**
 * Reusable accessible loading, empty, offline, and error/retry presentation.
 * Screens using [ScreenState.Content] simply leave this view hidden and show their content.
 */
class ScreenStateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val binding = ViewScreenStateBinding.inflate(
        LayoutInflater.from(context),
        this,
        true,
    )

    init {
        visibility = View.GONE
    }

    fun render(
        state: ScreenState<*>,
        onRetry: (() -> Unit)? = null,
        emptyTitleRes: Int = R.string.state_empty,
        emptyMessageRes: Int = R.string.state_empty_message,
    ) {
        when (state) {
            is ScreenState.Content -> {
                visibility = View.GONE
            }

            ScreenState.Loading -> show(
                titleRes = R.string.state_loading,
                messageRes = R.string.state_loading_message,
                showProgress = true,
                onRetry = null,
            )

            ScreenState.Empty -> show(
                titleRes = emptyTitleRes,
                messageRes = emptyMessageRes,
                showProgress = false,
                onRetry = null,
            )

            ScreenState.Offline -> show(
                titleRes = R.string.state_offline,
                messageRes = R.string.state_offline_message,
                showProgress = false,
                onRetry = onRetry,
            )

            is ScreenState.Error -> show(
                titleRes = R.string.state_error,
                messageRes = state.messageRes,
                showProgress = false,
                onRetry = onRetry,
            )
        }
    }

    private fun show(
        titleRes: Int,
        messageRes: Int,
        showProgress: Boolean,
        onRetry: (() -> Unit)?,
    ) {
        visibility = View.VISIBLE
        binding.stateProgress.isVisible = showProgress
        binding.stateTitle.setText(titleRes)
        binding.stateMessage.setText(messageRes)
        binding.stateAction.isVisible = onRetry != null
        binding.stateAction.setOnClickListener(
            if (onRetry != null) View.OnClickListener { onRetry() } else null,
        )
    }
}
