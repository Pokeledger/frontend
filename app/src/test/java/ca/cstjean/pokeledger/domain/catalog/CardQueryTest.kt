package ca.cstjean.pokeledger.domain.catalog

import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardQueryTest {
    private fun query(text: String, field: SearchField) = CardQuery(text = text, field = field)

    @Test
    fun aName_ofAtMost100Characters_isValid() {
        assertNull(query("a".repeat(100), SearchField.NAME).validate())
        assertEquals(
            SearchInputError.NAME_TOO_LONG,
            query("a".repeat(101), SearchField.NAME).validate()
        )
        assertNull(query("   ", SearchField.POKEDEX_NUMBER).validate())
    }

    @Test
    fun aPokedexNumber_isFrom1To1025_withAtMostFourDigits() {
        assertEquals(133, query("0133", SearchField.POKEDEX_NUMBER).pokedexNumber)
        assertEquals(1025, query("1025", SearchField.POKEDEX_NUMBER).pokedexNumber)
        listOf("0", "1026", "00001", "12a").forEach {
            assertEquals(
                SearchInputError.INVALID_POKEDEX_NUMBER,
                query(it, SearchField.POKEDEX_NUMBER).validate()
            )
        }
        assertNull(query("133", SearchField.NAME).pokedexNumber)
    }

    @Test
    fun aCollectorNumber_usesLettersDigitsSlashAndDash() {
        assertNull(query("SV-133/165", SearchField.COLLECTOR_NUMBER).validate())
        assertEquals(
            SearchInputError.INVALID_COLLECTOR_NUMBER,
            query("133 165", SearchField.COLLECTOR_NUMBER).validate()
        )
        assertEquals(
            SearchInputError.INVALID_COLLECTOR_NUMBER,
            query("1".repeat(17), SearchField.COLLECTOR_NUMBER).validate()
        )
    }

    @Test
    fun theFilters_areCriteria() {
        assertFalse(CardQuery().hasFilter)
        assertTrue(CardQuery(setId = "a").hasFilter)
        assertTrue(CardQuery(rarity = "Rare").hasFilter)
        assertTrue(CardQuery(finish = Finish.HOLO).hasFilter)
        assertTrue(CardQuery(category = CardCategory.ENERGY).hasFilter)
    }

    @Test
    fun collectorNumbers_compareWithoutTotalNorLeadingZeros() {
        assertTrue(sameCollectorNumber("133", "133"))
        assertTrue(sameCollectorNumber("0133", "133/165"))
        assertTrue(sameCollectorNumber("133/165", "133"))
        assertFalse(sameCollectorNumber("134", "133"))
        assertFalse(sameCollectorNumber("133", null))
        assertFalse(sameCollectorNumber("000", "012"))
    }

    @Test
    fun theCategory_isReadFromTheSupertype_withoutCaseNorAccent() {
        assertEquals(CardCategory.POKEMON, CardCategory.fromApi("Pokémon"))
        assertEquals(CardCategory.POKEMON, CardCategory.fromApi("POKEMON"))
        assertEquals(CardCategory.TRAINER, CardCategory.fromApi("trainer"))
        assertNull(CardCategory.fromApi("Item"))
        assertNull(CardCategory.fromApi(null))
    }

    @Test
    fun ownedCards_groupThePossessionsOfOneCard() {
        val eevee =
            CatalogCard(
                "e",
                "Eevee",
                null,
                "151",
                CardCategory.POKEMON,
                null,
                Finish.entries,
                false
            )
        val jolteon = eevee.copy(id = "j", name = "Jolteon")
        val possessions = listOf(
            Possession("1", eevee, Finish.REVERSE, Int.MAX_VALUE),
            Possession("2", jolteon, Finish.NORMAL, 1),
            Possession("3", eevee, Finish.NORMAL, 5)
        )

        val owned = OwnedCard.group(possessions)

        assertEquals(listOf("e", "j"), owned.map { it.card.id })
        assertEquals(listOf(Finish.NORMAL, Finish.REVERSE), owned[0].possessions.map { it.finish })
        // Never more than the largest quantity.
        assertEquals(Int.MAX_VALUE, owned[0].total)
    }
}
