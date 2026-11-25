package ca.cstjean.pokeledger.data.catalog

import ca.cstjean.pokeledger.data.catalog.mock.MockCatalogApi
import ca.cstjean.pokeledger.data.catalog.remote.CatalogCardDto
import ca.cstjean.pokeledger.data.catalog.remote.MatchRequestDto
import ca.cstjean.pokeledger.data.catalog.remote.printedNumberOf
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
    fun theReadNumber_isAskedAsPrinted_withoutItsTotal() {
        assertEquals("025", printedNumberOf("025/165"))
        assertEquals("TG01", printedNumberOf(" TG01 / TG30"))
        assertEquals("133", printedNumberOf("133"))
        assertEquals(null, printedNumberOf(" /165"))
        assertEquals(null, printedNumberOf(null))
    }
}
