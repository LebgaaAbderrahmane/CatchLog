package com.lebgaa.catchlog.ui.trips

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.databinding.ItemTripBinding
import com.lebgaa.catchlog.domain.model.TripStatus
import com.lebgaa.catchlog.ui.common.FormParsers

class TripAdapter(
    private val onClick: (TripListItem) -> Unit,
) : ListAdapter<TripListItem, TripAdapter.ViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemTripBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position), onClick)
    }

    class ViewHolder(
        private val binding: ItemTripBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TripListItem, onClick: (TripListItem) -> Unit) {
            val context = binding.root.context
            binding.tripReference.text = item.trip.tripReference
            binding.tripStatus.setText(
                when (item.trip.status) {
                    TripStatus.DRAFT -> R.string.trip_status_draft
                    TripStatus.ACTIVE -> R.string.trip_status_active
                    TripStatus.SUBMITTED -> R.string.trip_status_submitted
                },
            )
            val departure = FormParsers.formatUtcDateTime(item.trip.departureAt)
            binding.tripMeta.text = context.getString(
                R.string.trip_meta_line,
                departure,
                item.vesselName ?: item.trip.captainNameSnapshot,
            )
            binding.root.contentDescription = context.getString(
                R.string.trip_detail_title,
            ) + ": " + item.trip.tripReference
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<TripListItem>() {
        override fun areItemsTheSame(oldItem: TripListItem, newItem: TripListItem): Boolean =
            oldItem.trip.id == newItem.trip.id

        override fun areContentsTheSame(oldItem: TripListItem, newItem: TripListItem): Boolean =
            oldItem == newItem
    }
}
