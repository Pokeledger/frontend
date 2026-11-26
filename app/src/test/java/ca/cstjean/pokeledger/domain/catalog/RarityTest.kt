package ca.cstjean.pokeledger.domain.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class RarityTest {
    @Test
    fun theProvidersNone_orABlank_isNoRarity() {
        assertEquals(null, knownRarity("None"))
        assertEquals(null, knownRarity(" none "))
        assertEquals(null, knownRarity(" "))
        assertEquals(null, knownRarity(null))
        assertEquals("Rare Holo", knownRarity(" Rare Holo "))
    }
}
