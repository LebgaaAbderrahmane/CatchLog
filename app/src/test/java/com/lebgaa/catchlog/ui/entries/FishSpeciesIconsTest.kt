package com.lebgaa.catchlog.ui.entries

import com.lebgaa.catchlog.domain.model.FishSpecies
import com.lebgaa.catchlog.domain.model.FishSpeciesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FishSpeciesIconsTest {

    @Test
    fun everyCatalogSpeciesMapsToItsOwnBundledIcon() {
        val resources = FishSpeciesCatalog.all.map { species ->
            requireNotNull(FishSpeciesIcons.drawableRes(species)) { "Missing icon for ${species.name}" }
        }
        assertEquals(FishSpeciesCatalog.all.size, resources.toSet().size)
    }

    @Test
    fun unknownSpeciesHasNoBundledIcon() {
        assertNull(FishSpeciesIcons.drawableRes(FishSpecies("Unknown Fish", "Inconnu")))
    }
}
