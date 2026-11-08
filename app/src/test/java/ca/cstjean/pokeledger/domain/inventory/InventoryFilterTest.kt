package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.catalog.SearchField
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.ui.addcard.card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryFilterTest {
    @Test
    fun aName_isTrimmed_andABlankNameIsNotSent() {
        assertEquals("eev", InventoryFilter(text = " eev ").name)
        assertNull(InventoryFilter(text = "   ").name)
        assertNull(InventoryFilter(text = "133", field = SearchField.POKEDEX_NUMBER).name)
    }

    @Test
    fun aPokedexNumber_isSentOnlyWhenValid() {
        val pokedex = InventoryFilter(field = SearchField.POKEDEX_NUMBER)

        assertEquals(133, pokedex.copy(text = " 0133 ").pokedexNumber)
        assertNull(pokedex.copy(text = "0").pokedexNumber)
        assertNull(pokedex.copy(text = "1026").pokedexNumber)
        assertNull(pokedex.copy(text = "1a").pokedexNumber)
        assertNull(InventoryFilter(text = "133").pokedexNumber)
    }

    @Test
    fun validation_followsTheSearchField() {
        val pokedex = InventoryFilter(field = SearchField.POKEDEX_NUMBER)

        assertNull(pokedex.validate())
        assertNull(pokedex.copy(text = "1025").validate())
        assertEquals(
            SearchInputError.INVALID_POKEDEX_NUMBER,
            pokedex.copy(text = "1026").validate()
        )
        assertEquals(SearchInputError.INVALID_POKEDEX_NUMBER, pokedex.copy(text = "-1").validate())
        assertEquals(
            SearchInputError.NAME_TOO_LONG,
            InventoryFilter(text = "x".repeat(101)).validate()
        )
        assertNull(InventoryFilter(text = "x".repeat(100)).validate())
    }

    @Test
    fun theOrder_isNotACriterion_butEveryFilterIs() {
        assertTrue(
            InventoryFilter(sort = InventorySort.SET, field = SearchField.POKEDEX_NUMBER).isEmpty
        )
        assertFalse(InventoryFilter(quantity = QuantityFilter.Exactly(1)).isEmpty)
        assertFalse(InventoryFilter(text = "e").isEmpty)
        assertFalse(InventoryFilter(finish = Finish.HOLO).isEmpty)
        assertFalse(InventoryFilter(cardId = "c").isEmpty)
    }

    @Test
    fun theDuplicatesView_isAtLeastTwoCopies() {
        assertEquals(QuantityFilter.AtLeast(2), QuantityFilter.DUPLICATES)
    }

    @Test
    fun theInventorySearch_offersNameAndPokedexOnly() {
        assertEquals(
            listOf(SearchField.NAME, SearchField.POKEDEX_NUMBER),
            InventoryFilter.SEARCH_FIELDS
        )
    }

    @Test
    fun aCard_addsTheDoublesOfItsFinishes_asTheServerCountedThem() {
        val eevee = card()
        val owned = OwnedCard.group(
            listOf(
                Possession("n", eevee, Finish.NORMAL, 1),
                Possession("h", eevee, Finish.HOLO, 1)
            )
        ).single()
        assertEquals(2, owned.total)
        assertEquals(0, owned.duplicates)
        assertTrue(owned.duplicated.isEmpty())

        val doubled = OwnedCard.group(
            listOf(
                Possession("r", eevee, Finish.REVERSE, 2, duplicates = 1),
                Possession("h", eevee, Finish.HOLO, 3, duplicates = 2),
                Possession("n", eevee, Finish.NORMAL, 1)
            )
        ).single()
        assertEquals(3, doubled.duplicates)
        assertEquals(listOf(Finish.HOLO, Finish.REVERSE), doubled.duplicated.map { it.finish })
    }

    @Test
    fun hugeDoubles_neverOverflow() {
        val owned = OwnedCard.group(
            listOf(
                Possession("a", card(), Finish.NORMAL, Int.MAX_VALUE, Int.MAX_VALUE - 1),
                Possession("b", card(), Finish.HOLO, Int.MAX_VALUE, Int.MAX_VALUE - 1)
            )
        ).single()

        assertEquals(Int.MAX_VALUE, owned.duplicates)
    }
}
