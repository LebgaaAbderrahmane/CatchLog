package com.lebgaa.catchlog.ui.vessels

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lebgaa.catchlog.databinding.ItemVesselBinding
import com.lebgaa.catchlog.domain.model.Vessel

class VesselAdapter(
    private val onClick: (Vessel) -> Unit,
) : ListAdapter<Vessel, VesselAdapter.ViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemVesselBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position), onClick)
    }

    class ViewHolder(
        private val binding: ItemVesselBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(vessel: Vessel, onClick: (Vessel) -> Unit) {
            binding.vesselName.text = vessel.name
            binding.vesselRegistration.text = vessel.registrationNumber.orEmpty()
            binding.vesselRegistration.visibility =
                if (vessel.registrationNumber.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
            binding.root.contentDescription = binding.root.context.getString(
                com.lebgaa.catchlog.R.string.vessel_open,
                vessel.name,
            )
            binding.root.setOnClickListener { onClick(vessel) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Vessel>() {
        override fun areItemsTheSame(oldItem: Vessel, newItem: Vessel): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Vessel, newItem: Vessel): Boolean = oldItem == newItem
    }
}
