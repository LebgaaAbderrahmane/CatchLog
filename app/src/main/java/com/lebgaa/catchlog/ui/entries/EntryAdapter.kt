package com.lebgaa.catchlog.ui.entries

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.lebgaa.catchlog.databinding.ItemEntryBinding

class EntryAdapter(
    private val onClick: (EntryListItem) -> Unit,
) : ListAdapter<EntryListItem, EntryAdapter.ViewHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(ItemEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position), onClick)
    }

    class ViewHolder(
        private val binding: ItemEntryBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: EntryListItem, onClick: (EntryListItem) -> Unit) {
            val context = binding.root.context
            binding.entryTitle.text = item.title
            binding.entrySubtitle.text = item.subtitle
            binding.entryDetails.text = item.details.orEmpty()
            binding.entryDetails.visibility =
                if (item.details.isNullOrBlank()) View.GONE else View.VISIBLE
            val details = item.details?.takeIf { it.isNotBlank() }
            binding.root.contentDescription = if (details == null) {
                context.getString(
                    com.lebgaa.catchlog.R.string.entry_item_description_no_details,
                    item.title,
                    item.subtitle,
                )
            } else {
                context.getString(
                    com.lebgaa.catchlog.R.string.entry_item_description,
                    item.title,
                    item.subtitle,
                    details,
                )
            }
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<EntryListItem>() {
        override fun areItemsTheSame(oldItem: EntryListItem, newItem: EntryListItem): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: EntryListItem, newItem: EntryListItem): Boolean =
            oldItem == newItem
    }
}
