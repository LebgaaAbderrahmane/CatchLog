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
            val context = binding.root.context
            val registration = vessel.registrationNumber?.takeIf { it.isNotBlank() }
            binding.vesselName.text = vessel.name
            binding.vesselRegistration.text = registration.orEmpty()
            binding.vesselRegistration.visibility =
                if (registration == null) android.view.View.GONE else android.view.View.VISIBLE
            binding.root.contentDescription = if (registration == null) {
                context.getString(
                    com.lebgaa.catchlog.R.string.vessel_item_description_no_registration,
                    vessel.name,
                )
            } else {
                context.getString(
                    com.lebgaa.catchlog.R.string.vessel_item_description,
                    vessel.name,
                    registration,
                )
            }
            binding.root.setOnClickListener { onClick(vessel) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Vessel>() {
        override fun areItemsTheSame(oldItem: Vessel, newItem: Vessel): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Vessel, newItem: Vessel): Boolean = oldItem == newItem
    }
}
