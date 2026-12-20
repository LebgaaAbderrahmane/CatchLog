package com.lebgaa.catchlog.ui.trips

import androidx.annotation.StringRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.TripStatus

@StringRes
fun tripStatusLabelRes(status: TripStatus): Int = when (status) {
    TripStatus.DRAFT -> R.string.trip_status_draft
    TripStatus.ACTIVE -> R.string.trip_status_active
    TripStatus.SUBMITTED -> R.string.trip_status_submitted
}
