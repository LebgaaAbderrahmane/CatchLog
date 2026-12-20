package com.lebgaa.catchlog.ui.sync

import android.content.Context
import androidx.annotation.StringRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.SyncErrorCode
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object SyncText {
    private val utcTimestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'", Locale.US)

    @StringRes
    fun headlineRes(state: SyncUiState): Int = when {
        state.isSyncing -> R.string.sync_state_syncing
        state.status.lastError != null -> R.string.sync_state_error
        state.status.conflictTripIds.isNotEmpty() -> R.string.sync_state_conflicts
        state.status.pendingCount > 0 -> R.string.sync_state_pending
        state.status.lastSuccessfulSyncAt != null -> R.string.sync_state_clean
        else -> R.string.sync_state_not_synced
    }

    @StringRes
    fun errorMessageRes(code: SyncErrorCode): Int = when (code) {
        SyncErrorCode.NETWORK -> R.string.sync_error_network
        SyncErrorCode.AUTH -> R.string.sync_error_auth
        SyncErrorCode.FORBIDDEN -> R.string.sync_error_forbidden
        SyncErrorCode.VALIDATION -> R.string.sync_error_validation
        SyncErrorCode.CONFLICT -> R.string.sync_error_conflict
        SyncErrorCode.UNKNOWN -> R.string.sync_error_unknown
    }

    fun detailText(context: Context, state: SyncUiState): String = when {
        state.isSyncing -> context.getString(R.string.sync_detail_syncing)
        state.status.lastError != null -> context.getString(
            errorMessageRes(state.status.lastError),
        )

        state.status.conflictTripIds.isNotEmpty() -> context.getString(
            R.string.sync_detail_conflicts,
            state.status.conflictTripIds.size,
        )

        state.status.pendingCount > 0 -> context.getString(
            R.string.sync_detail_pending,
            state.status.pendingCount,
        )

        state.status.lastSuccessfulSyncAt != null -> context.getString(R.string.sync_detail_clean)
        else -> context.getString(R.string.sync_detail_not_synced)
    }

    fun landingSummary(context: Context, state: SyncUiState): String = when {
        state.isSyncing -> context.getString(
            R.string.sync_landing_syncing,
            state.status.pendingCount,
        )

        state.status.lastError != null -> context.getString(
            R.string.sync_landing_error,
            state.status.pendingCount,
        )

        state.status.conflictTripIds.isNotEmpty() -> context.getString(
            R.string.sync_landing_conflicts,
            state.status.conflictTripIds.size,
            state.status.pendingCount,
        )

        state.status.pendingCount > 0 -> context.getString(
            R.string.sync_landing_pending,
            state.status.pendingCount,
        )

        state.status.lastSuccessfulSyncAt != null -> context.getString(
            R.string.sync_landing_clean,
            formatUtcTimestamp(state.status.lastSuccessfulSyncAt),
        )

        else -> context.getString(R.string.sync_landing_not_synced)
    }

    fun eventMessage(context: Context, event: SyncUiEvent): String = when (event) {
        is SyncUiEvent.Completed -> when {
            event.conflictCount > 0 -> context.getString(
                R.string.sync_summary_conflicts,
                event.pushedCount,
                event.pulledCount,
                event.conflictCount,
            )

            event.pendingCount > 0 -> context.getString(
                R.string.sync_summary_partial,
                event.pushedCount,
                event.pulledCount,
                event.pendingCount,
            )

            else -> context.getString(
                R.string.sync_summary_success,
                event.pushedCount,
                event.pulledCount,
            )
        }

        is SyncUiEvent.Failed -> context.getString(errorMessageRes(event.code))
        SyncUiEvent.Offline -> context.getString(R.string.sync_offline_tap_message)
        SyncUiEvent.AlreadyRunning -> context.getString(R.string.sync_already_running)
    }

    fun formatUtcTimestamp(epochMillis: Long): String =
        utcTimestampFormatter.format(Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC))
}
