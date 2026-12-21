package com.lebgaa.catchlog.ui.trips

import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.ItemTripBinding
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.ui.common.FormParsers

fun ItemTripBinding.bind(item: TripListItem, onClick: (TripListItem) -> Unit) {
    val context = root.context
    tripReference.text = item.trip.tripReference
    val statusRes = when (item.trip.status) {
        TripStatus.DRAFT -> R.string.trip_status_draft
        TripStatus.ACTIVE -> R.string.trip_status_active
        TripStatus.SUBMITTED -> R.string.trip_status_submitted
    }
    val statusLabel = context.getString(statusRes)
    tripStatus.setText(statusRes)
    val meta = context.getString(
        R.string.trip_meta_line,
        FormParsers.formatUtcDateTime(item.trip.departureAt),
        item.vesselName ?: item.trip.captainNameSnapshot,
    )
    tripMeta.text = meta
    root.contentDescription = context.getString(
        R.string.trip_item_description,
        item.trip.tripReference,
        statusLabel,
        meta,
    )
    root.setOnClickListener { onClick(item) }
}
