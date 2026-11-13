package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.ui.addcard.card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a tile shows of the finishes and photos of a card (P2A26E1-147), and the Pokémon filter. */
class OwnedCardFinishTest {
    private val eevee = card()

    private fun owned(vararg possessions: Possession) = OwnedCard(eevee, possessions.toList())

    @Test
    fun theTile_shinesWithTheFoilOwned_holoFirst() {
        val normal = Possession("n", eevee, Finish.NORMAL, 1)
        val reverse = Possession("r", eevee, Finish.REVERSE, 1)
        val holo = Possession("h", eevee, Finish.HOLO, 1)

        assertEquals(Finish.HOLO, owned(normal, reverse, holo).showcaseFinish)
        assertEquals(Finish.REVERSE, owned(normal, reverse).showcaseFinish)
        assertEquals(Finish.NORMAL, owned(normal).showcaseFinish)
        assertNull(owned().showcaseFinish)
        assertEquals(listOf(Finish.NORMAL, Finish.REVERSE), owned(reverse, normal).finishes)
    }

    @Test
    fun theTile_showsThePhotoOfACopy_theShowcaseOneFirst() {
        val normal = Possession("n", eevee, Finish.NORMAL, 1, photoUrl = "https://p/n.jpg")
        val holo = Possession("h", eevee, Finish.HOLO, 1, photoUrl = "https://p/h.jpg")
        val plainHolo = holo.copy(photoUrl = null)

        assertEquals("https://p/h.jpg", owned(normal, holo).photoUrl)
        assertEquals("https://p/n.jpg", owned(normal, plainHolo).photoUrl)
        assertNull(owned(plainHolo).photoUrl)
    }

    @Test
    fun theCopyChosenForTheInventory_givesTheTileItsPictureAndShine() {
        val normal = Possession("n", eevee, Finish.NORMAL, 1, photoUrl = "https://p/n.jpg")
        val holo = Possession("h", eevee, Finish.HOLO, 1, photoUrl = "https://p/h.jpg")

        val normalShown = owned(normal.copy(isCover = true), holo)
        assertEquals(Finish.NORMAL, normalShown.showcaseFinish)
        assertEquals("https://p/n.jpg", normalShown.photoUrl)
        // The copy chosen has no photo: the picture of the card, never the photo of another copy.
        val plainShown = owned(normal.copy(photoUrl = null, isCover = true), holo)
        assertNull(plainShown.photoUrl)
        assertEquals(normal.id, plainShown.cover?.id)
    }

    @Test
    fun thePokemonFilter_isACriterion_andDisagreesWithAnotherTypedNumber() {
        assertFalse(InventoryFilter(pokemon = 133).isEmpty)
        assertEquals(133, InventoryFilter(pokemon = 133).pokedexFilter)
        assertEquals(25, InventoryFilter("25", SearchField.POKEDEX_NUMBER).pokedexFilter)
        assertTrue(InventoryFilter("25", SearchField.POKEDEX_NUMBER, pokemon = 133).isContradictory)
        assertFalse(
            InventoryFilter("133", SearchField.POKEDEX_NUMBER, pokemon = 133).isContradictory
        )
        assertFalse(InventoryFilter("Eevee", pokemon = 133).isContradictory)
    }
}
