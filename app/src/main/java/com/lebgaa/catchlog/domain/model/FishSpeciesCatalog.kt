package com.lebgaa.catchlog.domain.model

import androidx.annotation.DrawableRes
import com.lebgaa.catchlog.R

data class FishSpecies(
    val name: String,
    val frenchName: String,
    @param:DrawableRes @get:DrawableRes val imageRes: Int,
)

object FishSpeciesCatalog {

    val all: List<FishSpecies> = listOf(
        FishSpecies("Anchovy", "Anchois", R.drawable.anchois),
        FishSpecies("Atlantic Bonito", "Bonite", R.drawable.bonite),
        FishSpecies("Barracuda", "Barracuda", R.drawable.barracudas),
        FishSpecies("Crab", "Crabe", R.drawable.crabe),
        FishSpecies("Eel", "Anguille", R.drawable.anguille),
        FishSpecies("Flounder", "Flet", R.drawable.flet),
        FishSpecies("Gilt-head Bream", "Dorade royale", R.drawable.dorade),
        FishSpecies("Hake", "Merlu", R.drawable.merlu),
        FishSpecies("Herring", "Hareng", R.drawable.hareng),
        FishSpecies("Lobster", "Homard", R.drawable.homard),
        FishSpecies("Mackerel", "Maquereau", R.drawable.maquereau),
        FishSpecies("Mahi-Mahi", "Coryphène", R.drawable.mahi_mahi),
        FishSpecies("Monkfish", "Lotte", R.drawable.lotte),
        FishSpecies("Mussel", "Moule", R.drawable.moule),
        FishSpecies("Octopus", "Poulpe", R.drawable.poulpe),
        FishSpecies("Ray", "Raie", R.drawable.raies),
        FishSpecies("Red Mullet", "Rouget", R.drawable.rouget),
        FishSpecies("Red Snapper", "Vivaneau rouge", R.drawable.vivaneau_rouge),
        FishSpecies("Salmon", "Saumon", R.drawable.saumon),
        FishSpecies("Sardine", "Sardine", R.drawable.sardine),
        FishSpecies("Sea Bass", "Loup de mer", R.drawable.loup_de_mer),
        FishSpecies("Shrimp", "Crevette", R.drawable.crevette),
        FishSpecies("Squid", "Calmar", R.drawable.calamar),
        FishSpecies("Swordfish", "Espadon", R.drawable.espadon),
        FishSpecies("Trout", "Truite", R.drawable.truite),
        FishSpecies("Tuna", "Thon", R.drawable.thon),
        FishSpecies("Turbot", "Turbot", R.drawable.turbot),
        FishSpecies("Whiting", "Merlan", R.drawable.merlan),
    )

    fun findByName(query: String): FishSpecies? {
        val normalized = query.trim()
        if (normalized.isEmpty()) return null
        return all.firstOrNull {
            it.name.equals(normalized, ignoreCase = true) ||
                it.frenchName.equals(normalized, ignoreCase = true)
        }
    }

    fun filterByNames(speciesNames: Collection<String>): List<FishSpecies> {
        val normalizedSet = speciesNames.map { it.trim().lowercase() }.toSet()
        return all.filter {
            it.name.lowercase() in normalizedSet || it.frenchName.lowercase() in normalizedSet
        }
    }
}
