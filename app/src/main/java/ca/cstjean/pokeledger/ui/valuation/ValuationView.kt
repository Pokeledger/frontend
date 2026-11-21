package ca.cstjean.pokeledger.ui.valuation

import ca.cstjean.pokeledger.domain.valuation.CollectionValuation
import ca.cstjean.pokeledger.domain.valuation.ValuedPossession

/** Which lines of the estimate are listed: all, those with a price, or those excluded from the total. */
enum class ValuationFilter { ALL, PRICED, UNPRICED }

/** Order of the lines: the highest subtotal first (lines without a price last), or by name. */
enum class ValuationSort { VALUE, NAME }

/** How many lines each filter keeps, shown on its chip. */
data class ValuationCounts(val all: Int, val priced: Int, val unpriced: Int)

val CollectionValuation.counts: ValuationCounts
    get() {
        val priced = items.count { it.price != null }
        return ValuationCounts(items.size, priced, items.size - priced)
    }

/** Copies with a known price: the ones the total adds up. */
val CollectionValuation.pricedCopies: Long
    get() = items.filter { it.price != null }.sumOf { it.quantity.toLong() }

private val byName = compareBy<ValuedPossession, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.setName.orEmpty() }
    .thenBy { it.finish.ordinal }
    .thenBy { it.id }

// An unknown price is never worth zero: such a line is not ranked among the values, it comes after them.
private val byValue = compareBy<ValuedPossession> { it.subtotal == null }
    .thenByDescending { it.subtotal }
    .then(byName)

/** The lines to list for [filter], in [sort] order. */
fun CollectionValuation.visibleItems(
    filter: ValuationFilter,
    sort: ValuationSort
): List<ValuedPossession> {
    val kept = when (filter) {
        ValuationFilter.ALL -> items
        ValuationFilter.PRICED -> items.filter { it.price != null }
        ValuationFilter.UNPRICED -> items.filter { it.price == null }
    }
    return kept.sortedWith(if (sort == ValuationSort.VALUE) byValue else byName)
}
