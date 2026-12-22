package com.lebgaa.catchlog.ui.entries

import androidx.annotation.DrawableRes
import com.lebgaa.catchlog.R
import com.lebgaa.catchlog.domain.model.FishSpecies

/** Maps the pure domain species catalog to the bundled local drawable icons. */
internal object FishSpeciesIcons {

    private val drawableBySpeciesName: Map<String, Int> = mapOf(
        "Anchovy" to R.drawable.anchois,
        "Atlantic Bonito" to R.drawable.bonite,
        "Barracuda" to R.drawable.barracudas,
        "Crab" to R.drawable.crabe,
        "Eel" to R.drawable.anguille,
        "Flounder" to R.drawable.flet,
        "Gilt-head Bream" to R.drawable.dorade,
        "Hake" to R.drawable.merlu,
        "Herring" to R.drawable.hareng,
        "Lobster" to R.drawable.homard,
        "Mackerel" to R.drawable.maquereau,
        "Mahi-Mahi" to R.drawable.mahi_mahi,
        "Monkfish" to R.drawable.lotte,
        "Mussel" to R.drawable.moule,
        "Octopus" to R.drawable.poulpe,
        "Ray" to R.drawable.raies,
        "Red Mullet" to R.drawable.rouget,
        "Red Snapper" to R.drawable.vivaneau_rouge,
        "Salmon" to R.drawable.saumon,
        "Sardine" to R.drawable.sardine,
        "Sea Bass" to R.drawable.loup_de_mer,
        "Shrimp" to R.drawable.crevette,
        "Squid" to R.drawable.calamar,
        "Swordfish" to R.drawable.espadon,
        "Trout" to R.drawable.truite,
        "Tuna" to R.drawable.thon,
        "Turbot" to R.drawable.turbot,
        "Whiting" to R.drawable.merlan,
    )

    @DrawableRes
    fun drawableRes(species: FishSpecies): Int? = drawableBySpeciesName[species.name]
}
