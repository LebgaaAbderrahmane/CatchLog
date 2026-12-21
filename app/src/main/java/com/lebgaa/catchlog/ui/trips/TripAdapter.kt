package com.lebgaa.catchlog.ui.trips

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lebgaa.catchlog.databinding.ItemTripBinding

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
            binding.bind(item, onClick)
        }
    }

    private object Diff : DiffUtil.ItemCallback<TripListItem>() {
        override fun areItemsTheSame(oldItem: TripListItem, newItem: TripListItem): Boolean =
            oldItem.trip.id == newItem.trip.id

        override fun areContentsTheSame(oldItem: TripListItem, newItem: TripListItem): Boolean =
            oldItem == newItem
    }
}
