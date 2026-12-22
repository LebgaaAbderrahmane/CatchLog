package com.lebgaa.catchlog.ui.entries

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Filter
import android.widget.ImageView
import android.widget.TextView
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.FishSpecies

class FishSpeciesDropdownAdapter(
    context: Context,
    private val items: List<FishSpecies>,
) : ArrayAdapter<FishSpecies>(context, R.layout.item_fish_species_dropdown, items) {

    private val noOpFilter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults =
            FilterResults().apply {
                values = items
                count = items.size
            }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            notifyDataSetChanged()
        }

        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? FishSpecies)?.name.orEmpty()
    }

    override fun getCount(): Int = items.size

    override fun getItem(position: Int): FishSpecies = items[position]

    override fun getFilter(): Filter = noOpFilter

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
        bindView(position, convertView, parent)

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
        bindView(position, convertView, parent)

    private fun bindView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_fish_species_dropdown, parent, false)
        val species = items[position]
        val image = view.findViewById<ImageView>(R.id.speciesImage)
        val iconRes = FishSpeciesIcons.drawableRes(species)
        if (iconRes != null) {
            image.setImageResource(iconRes)
            image.visibility = View.VISIBLE
        } else {
            image.setImageDrawable(null)
            image.visibility = View.INVISIBLE
        }
        view.findViewById<TextView>(R.id.speciesName).text = species.name
        return view
    }
}
