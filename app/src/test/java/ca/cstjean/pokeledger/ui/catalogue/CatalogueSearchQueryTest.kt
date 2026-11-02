package ca.cstjean.pokeledger.ui.catalogue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueSearchQueryTest {
    @Test
    fun blankQuery_isNotASearchUnlessAFilterIsSet() {
        assertTrue(CatalogueSearchQuery().isBlank)
        assertTrue(CatalogueSearchQuery(text = "   ").isBlank)
        assertFalse(CatalogueSearchQuery(extensionId = "151").isBlank)
        assertFalse(CatalogueSearchQuery(category = CardCategory.Promo).isBlank)
        assertNull(CatalogueSearchQuery(text = " ").validate())
    }

    @Test
    fun name_acceptsAnyTextUpToTheLimit() {
        assertNull(name("Eevee").validate())
        assertNull(name("a".repeat(MAX_NAME_LENGTH)).validate())
        assertEquals(
            CatalogueSearchInputError.NameTooLong,
            name("a".repeat(MAX_NAME_LENGTH + 1)).validate()
        )
    }

    @Test
    fun pokedexNumber_acceptsOnlyNationalNumbers() {
        mapOf("133" to 133, " 0133 " to 133, "1" to 1, "$MAX_POKEDEX_NUMBER" to MAX_POKEDEX_NUMBER)
            .forEach { (text, number) ->
                assertNull(text, pokedex(text).validate())
                assertEquals(text, number, pokedex(text).pokedexNumber)
            }
        listOf("0", "${MAX_POKEDEX_NUMBER + 1}", "12a", "-1", "1.5", "99999", "00133")
            .forEach { text ->
                assertEquals(
                    text,
                    CatalogueSearchInputError.InvalidPokedexNumber,
                    pokedex(text).validate()
                )
            }
        assertNull(name("133").pokedexNumber)
    }

    @Test
    fun collectionNumber_acceptsPrintedFormats() {
        listOf("133/165", "TG05", "SWSH-001", "034", "a".repeat(MAX_COLLECTION_NUMBER_LENGTH))
            .forEach { assertNull(it, collection(it).validate()) }
        listOf("133 165", "133#", "a".repeat(MAX_COLLECTION_NUMBER_LENGTH + 1)).forEach {
            assertEquals(
                it,
                CatalogueSearchInputError.InvalidCollectionNumber,
                collection(it).validate()
            )
        }
    }

    @Test
    fun sameCollectionNumber_ignoresTotalAndLeadingZeros() {
        assertTrue(sameCollectionNumber("133", "133/165"))
        assertTrue(sameCollectionNumber("0133", "133/165"))
        assertTrue(sameCollectionNumber(" 133/165 ", "133/165"))
        assertTrue(sameCollectionNumber("34", "034"))
        assertTrue(sameCollectionNumber("tg05", "TG05"))
        assertTrue(sameCollectionNumber("0", "0"))
        assertFalse(sameCollectionNumber("134", "133/165"))
        assertFalse(sameCollectionNumber("000", "034"))
        assertFalse(sameCollectionNumber("/", "/165"))
        assertFalse(sameCollectionNumber("133", null))
    }

    private fun name(text: String) = CatalogueSearchQuery(text = text)

    private fun pokedex(text: String) =
        CatalogueSearchQuery(text = text, field = CatalogueSearchField.PokedexNumber)

    private fun collection(text: String) =
        CatalogueSearchQuery(text = text, field = CatalogueSearchField.CollectionNumber)
}
