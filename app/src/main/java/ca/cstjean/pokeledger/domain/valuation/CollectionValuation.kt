package ca.cstjean.pokeledger.domain.valuation

import ca.cstjean.pokeledger.domain.catalog.Finish
import ca.cstjean.pokeledger.domain.common.RequestFailure
import java.math.BigDecimal
import java.time.Instant

/** [isReadDate]: the source gives no date, so [referencedAt] is when the server read the price. */
data class ReferencePrice(
    val amount: BigDecimal,
    val source: String,
    val referencedAt: Instant,
    val isReadDate: Boolean = false
)

enum class MissingPriceReason {
    UNKNOWN,
    SOURCE_UNAVAILABLE
}

data class ValuedPossession(
    val id: String,
    val cardId: String,
    val name: String,
    val setName: String?,
    val number: String?,
    val finish: Finish,
    val quantity: Int,
    val price: ReferencePrice?,
    val missingReason: MissingPriceReason?
) {
    val subtotal: BigDecimal? get() = price?.amount?.multiply(quantity.toBigDecimal())
}

/** Complete server snapshot; unknown prices never count as zero. No currency conversion. */
data class CollectionValuation(
    val currency: String,
    val estimatedAt: Instant,
    val total: BigDecimal?,
    val items: List<ValuedPossession>
) {
    val unpricedCopies: Long get() = items.filter {
        it.price == null
    }.sumOf { it.quantity.toLong() }
    val unpricedCards: Int get() = items.filter { it.price == null }.distinctBy { it.cardId }.size
    val sourceUnavailable: Boolean get() = items.any {
        it.missingReason == MissingPriceReason.SOURCE_UNAVAILABLE
    }
}

sealed interface ValuationResult {
    data class Success(val valuation: CollectionValuation) : ValuationResult

    data class Failed(val failure: RequestFailure) : ValuationResult
}

interface ValuationRepository {
    suspend fun estimate(): ValuationResult
}
