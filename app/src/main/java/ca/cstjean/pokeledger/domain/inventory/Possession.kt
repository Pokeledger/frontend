package ca.cstjean.pokeledger.domain.inventory

import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.Finish

/**
 * Cards owned by the user in one finish (RM-INV-01): the user comes from the session. [duplicates] is
 * counted by the server (`max(quantity - 1, 0)`, Q7): the app shows it, it never computes it.
 */
data class Possession(
    val id: String,
    val card: CatalogCard,
    val finish: Finish,
    val quantity: Int,
    val duplicates: Int = 0,
    /** The photo of the user's own copy, shown instead of the catalog picture; null without one. */
    val photoUrl: String? = null
)

/** Every finish owned of one card, as the inventory grid and the card detail show it. */
data class OwnedCard(val card: CatalogCard, val possessions: List<Possession>) {
    /** Copies in every finish; never more than the largest quantity. */
    val total: Int
        get() = possessions.sumOf {
            it.quantity.toLong()
        }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    /** Extra copies, finish by finish: 1 normal + 1 holo has none (Q7). */
    val duplicates: Int
        get() = possessions.sumOf {
            it.duplicates.toLong()
        }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    /** The finishes that have a duplicate, in the order of [Finish]. */
    val duplicated: List<Possession> get() = possessions.filter { it.duplicates > 0 }

    /** The finishes owned, in the order of [Finish]. */
    val finishes: List<Finish> get() = possessions.map {
        it.finish
    }.distinct().sortedBy { it.ordinal }

    /**
     * The finish whose shine the tile shows: holo, then reverse, then normal (no shine), so a card owned
     * holo looks holo even if a normal copy is owned too.
     */
    val showcaseFinish: Finish?
        get() = SHOWCASE_ORDER.firstOrNull { it in finishes }

    /** The photo of a copy, if one has one: the copy of [showcaseFinish] first. */
    val photoUrl: String?
        get() = possessions.sortedBy { SHOWCASE_ORDER.indexOf(it.finish) }
            .firstNotNullOfOrNull { it.photoUrl }

    companion object {
        private val SHOWCASE_ORDER = listOf(Finish.HOLO, Finish.REVERSE, Finish.NORMAL)

        /**
         * Groups [possessions] by card, in the order of their first appearance, finishes in the order of
         * [Finish]. A card split over two pages is merged once both are loaded.
         */
        fun group(possessions: List<Possession>): List<OwnedCard> = possessions
            .groupBy { it.card.id }
            .values
            .map { same -> OwnedCard(same.first().card, same.sortedBy { it.finish.ordinal }) }
    }
}
