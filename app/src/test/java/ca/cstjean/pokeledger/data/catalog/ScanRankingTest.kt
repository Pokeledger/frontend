package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.printedNumberForms
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanRankingTest {
    private val matcher = MockCatalogApi(Json, 0)
    private val cards = listOf(
        CatalogCardDto("wrong-total", "Annihilape", number = "109", printedTotal = 258),
        CatalogCardDto("wrong-name", "Mankey", number = "109", printedTotal = 198),
        CatalogCardDto("both", "Annihilape", number = "109", printedTotal = 198),
        CatalogCardDto("name-only", "Annihilape", number = "41", printedTotal = 120)
    )

    @Test
    fun fullNumberAndPartialKnownName_comeBeforeEitherKeyAlone() {
        val result = matcher.matchFromCards(MatchRequestDto("nihil", "0109/0198"), 1, 10, cards)
        assertEquals("both", result.items.first().id)
        assertEquals(4, result.total)
        assertEquals("wrong-name", result.items[1].id)
    }

    @Test
    fun numberAlone_findsCandidates_andUsesPrintedTotal() {
        val result = matcher.matchFromCards(
            MatchRequestDto(collectorNumber = "109/198"),
            1,
            10,
            cards
        )
        assertEquals(listOf("both", "wrong-name", "wrong-total"), result.items.map { it.id })
    }

    @Test
    fun aNumberWithItsOwnDenominator_doesNotLoseToTheSetSize() {
        val card = cards.first().copy(number = "109/198", printedTotal = 258)
        val result = matcher.matchFromCards(
            MatchRequestDto("Annihilape", "109/198"),
            1,
            1,
            listOf(cards[0], card)
        )
        assertEquals("109/198", result.items.single().number)
    }

    @Test
    fun theReadNumber_isAskedAsPrintedAndWithoutLeadingZeros() {
        assertEquals(listOf("025", "25"), printedNumberForms("025/165"))
        assertEquals(listOf("TG01"), printedNumberForms(" TG01 / TG30"))
        assertEquals(listOf("000", "0"), printedNumberForms("000/100"))
        assertEquals(listOf("133"), printedNumberForms("133"))
        assertEquals(emptyList<String>(), printedNumberForms(" /165"))
        assertEquals(emptyList<String>(), printedNumberForms(null))
    }
}
