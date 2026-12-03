package ca.cstjean.pokeledger.data.valuation

import ca.cstjean.pokeledger.data.valuation.remote.CollectionValuationDto
import ca.cstjean.pokeledger.data.valuation.remote.ReferencePriceDto
import ca.cstjean.pokeledger.data.valuation.remote.ValuedPossessionDto
import ca.cstjean.pokeledger.domain.valuation.MissingPriceReason
import java.math.BigDecimal
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ValuationMappersTest {
    private val at = "2026-11-13T19:00:00Z"
    private val price = ReferencePriceDto("0.10", "Example provider", at)
    private val item = ValuedPossessionDto(
        "p1",
        "c1",
        "Eevee",
        finish = "normal",
        quantity = 3,
        price = price
    )
    private val snapshot = CollectionValuationDto("CAD", at, "0.30", listOf(item))

    @Test
    fun decimalsAreExact_andMissingPricesAreNotZero() {
        val unknown = item.copy(id = "p2", finish = "holo", price = null, missingReason = "unknown")
        val unavailable = unknown.copy(
            id = "p3",
            cardId = "c2",
            finish = "reverse",
            missingReason = "source_unavailable"
        )
        val result = snapshot.copy(items = listOf(item, unknown, unavailable)).toDomain()
        assertEquals(BigDecimal("0.30"), result.total)
        assertEquals(BigDecimal("0.30"), result.items.first().subtotal)
        assertEquals(2, result.unpricedCards)
        assertEquals(6L, result.unpricedCopies)
        assertTrue(result.sourceUnavailable)
        assertEquals(MissingPriceReason.UNKNOWN, result.items[1].missingReason)
        assertNull(result.items[1].subtotal)
    }

    @Test
    fun aReadDateIsKept_andIsFalseWhenTheServerDoesNotSendIt() {
        val read = snapshot.copy(
            items = listOf(item.copy(price = price.copy(referencedAtIsReadDate = true)))
        ).toDomain()
        assertTrue(read.items.first().price!!.isReadDate)
        assertFalse(snapshot.toDomain().items.first().price!!.isReadDate)
    }

    @Test
    fun emptyUnknownAndZeroAreThreeDifferentValidStates() {
        val empty = snapshot.copy(total = null, items = emptyList()).toDomain()
        assertTrue(empty.items.isEmpty())
        assertNull(empty.total)
        assertFalse(empty.sourceUnavailable)
        val unknown = snapshot.copy(
            total = null,
            items = listOf(item.copy(price = null, missingReason = "unknown"))
        ).toDomain()
        assertNull(unknown.total)
        assertEquals(3L, unknown.unpricedCopies)
        val zero = snapshot.copy(
            total = "0.00",
            items = listOf(item.copy(price = price.copy(amount = "0.00")))
        ).toDomain()
        assertEquals(BigDecimal("0.00"), zero.total)
        assertEquals(0L, zero.unpricedCopies)
    }

    @Test
    fun largeQuantitiesAndTenThousandCards_doNotOverflowOrTruncate() {
        val items = (1..10_000).map {
            item.copy(id = "p$it", cardId = "c$it", quantity = Int.MAX_VALUE)
        }
        val total = BigDecimal("0.10").multiply(Int.MAX_VALUE.toBigDecimal())
            .multiply(10_000.toBigDecimal())
        val result = snapshot.copy(total = total.toPlainString(), items = items).toDomain()
        assertEquals(10_000, result.items.size)
        assertEquals(total, result.total)
    }

    @Test
    fun malformedIncompleteAndContradictorySnapshotsAreRejectedWhole() {
        val invalid = listOf(
            snapshot.copy(currency = "???"),
            snapshot.copy(currency = "XXX"),
            snapshot.copy(estimatedAt = "yesterday"),
            snapshot.copy(total = "0.31"),
            snapshot.copy(total = null),
            snapshot.copy(total = "-0.30"),
            snapshot.copy(total = "3e-1"),
            snapshot.copy(total = "0.300"),
            snapshot.copy(items = listOf(item, item)),
            snapshot.copy(items = listOf(item, item.copy(id = "another"))),
            snapshot.copy(items = listOf(item.copy(id = ""))),
            snapshot.copy(items = listOf(item.copy(cardId = ""))),
            snapshot.copy(items = listOf(item.copy(name = " "))),
            snapshot.copy(items = listOf(item.copy(quantity = 0))),
            snapshot.copy(items = listOf(item.copy(finish = "promo"))),
            snapshot.copy(items = listOf(item.copy(price = null))),
            snapshot.copy(items = listOf(item.copy(missingReason = "unknown"))),
            snapshot.copy(items = listOf(item.copy(missingReason = "new_reason"))),
            snapshot.copy(items = listOf(item.copy(price = price.copy(amount = "NaN")))),
            snapshot.copy(items = listOf(item.copy(price = price.copy(amount = "-1.00")))),
            snapshot.copy(items = listOf(item.copy(price = price.copy(amount = "0.001")))),
            snapshot.copy(items = listOf(item.copy(price = price.copy(source = "")))),
            snapshot.copy(items = listOf(item.copy(price = price.copy(referencedAt = "bad")))),
            snapshot.copy(
                items = listOf(item.copy(price = price.copy(referencedAt = "2027-01-01T00:00:00Z")))
            ),
            snapshot.copy(total = "0.00", items = emptyList())
        )
        invalid.forEach { dto ->
            assertThrows(dto.toString(), SerializationException::class.java) { dto.toDomain() }
        }
    }

    @Test
    fun currencyPrecisionIsRespected_withoutConversion() {
        val yen = snapshot.copy(
            currency = "JPY",
            total = "3",
            items = listOf(item.copy(price = price.copy(amount = "1")))
        ).toDomain()
        assertEquals("JPY", yen.currency)
        assertEquals(BigDecimal("3"), yen.total)
    }
}
