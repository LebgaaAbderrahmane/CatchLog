package com.lebgaa.catchlog.domain.model

data class FishSpecies(
    val name: String,
    val frenchName: String,
)

object FishSpeciesCatalog {

    val all: List<FishSpecies> = listOf(
        FishSpecies("Anchovy", "Anchois"),
        FishSpecies("Atlantic Bonito", "Bonite"),
        FishSpecies("Barracuda", "Barracuda"),
        FishSpecies("Crab", "Crabe"),
        FishSpecies("Eel", "Anguille"),
        FishSpecies("Flounder", "Flet"),
        FishSpecies("Gilt-head Bream", "Dorade royale"),
        FishSpecies("Hake", "Merlu"),
        FishSpecies("Herring", "Hareng"),
        FishSpecies("Lobster", "Homard"),
        FishSpecies("Mackerel", "Maquereau"),
        FishSpecies("Mahi-Mahi", "Coryphène"),
        FishSpecies("Monkfish", "Lotte"),
        FishSpecies("Mussel", "Moule"),
        FishSpecies("Octopus", "Poulpe"),
        FishSpecies("Ray", "Raie"),
        FishSpecies("Red Mullet", "Rouget"),
        FishSpecies("Red Snapper", "Vivaneau rouge"),
        FishSpecies("Salmon", "Saumon"),
        FishSpecies("Sardine", "Sardine"),
        FishSpecies("Sea Bass", "Loup de mer"),
        FishSpecies("Shrimp", "Crevette"),
        FishSpecies("Squid", "Calmar"),
        FishSpecies("Swordfish", "Espadon"),
        FishSpecies("Trout", "Truite"),
        FishSpecies("Tuna", "Thon"),
        FishSpecies("Turbot", "Turbot"),
        FishSpecies("Whiting", "Merlan"),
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
