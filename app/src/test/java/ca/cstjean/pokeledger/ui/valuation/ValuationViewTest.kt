package ca.cstjean.pokeledger.ui.valuation

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.MissingPriceReason
import ca.cstjean.pokeledger.domain.valuation.ReferencePrice
import ca.cstjean.pokeledger.domain.valuation.ValuedPossession
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ValuationViewTest {
    private val at = Instant.parse("2026-11-13T19:00:00Z")

    private fun line(id: String, name: String, amount: String?, quantity: Int = 1) =
        ValuedPossession(
            id = id,
            cardId = "c-$id",
            name = name,
            setName = "151",
            number = id,
            finish = Finish.NORMAL,
            quantity = quantity,
            price = amount?.let { ReferencePrice(BigDecimal(it), "Source", at) },
            missingReason = if (amount == null) MissingPriceReason.UNKNOWN else null
        )

    private val cheapMany = line("a", "Abra", "1.00", quantity = 5) // subtotal 5.00
    private val dear = line("b", "Zapdos", "4.00") // subtotal 4.00
    private val noPrice = line("c", "Aggron", null)
    private val freeCard = line("d", "Bulbasaur", "0.00") // a known zero is a price
    private val valuation =
        CollectionValuation(
            "CAD",
            at,
            BigDecimal("9.00"),
            listOf(dear, noPrice, freeCard, cheapMany)
        )

    @Test
    fun byValue_putsTheHighestSubtotalFirst_andLinesWithoutPriceLast() {
        assertEquals(
            listOf("a", "b", "d", "c"),
            valuation.visibleItems(ValuationFilter.ALL, ValuationSort.VALUE).map { it.id }
        )
    }

    @Test
    fun byName_ignoresTheCase() {
        val lower = line("e", "abra", null)
        assertEquals(
            listOf("a", "e", "c", "d", "b"),
            valuation.copy(items = valuation.items + lower)
                .visibleItems(ValuationFilter.ALL, ValuationSort.NAME).map { it.id }
        )
    }

    @Test
    fun theFilters_keepPricedOrUnpricedLines_aZeroPriceBeingPriced() {
        assertEquals(
            listOf("a", "b", "d"),
            valuation.visibleItems(ValuationFilter.PRICED, ValuationSort.VALUE).map { it.id }
        )
        assertEquals(
            listOf("c"),
            valuation.visibleItems(ValuationFilter.UNPRICED, ValuationSort.VALUE).map { it.id }
        )
    }

    @Test
    fun theCounts_andThePricedCopies() {
        assertEquals(ValuationCounts(all = 4, priced = 3, unpriced = 1), valuation.counts)
        assertEquals(7L, valuation.pricedCopies)
    }
}
