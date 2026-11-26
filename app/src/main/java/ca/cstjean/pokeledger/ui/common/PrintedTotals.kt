package ca.cstjean.pokeledger.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import ca.cstjean.pokeledger.domain.catalog.CatalogCard
import ca.cstjean.pokeledger.domain.catalog.PrintedTotalRepository
import ca.cstjean.pokeledger.domain.catalog.collectorNumberWith
import ca.cstjean.pokeledger.domain.catalog.printedNumberWith
import ca.cstjean.pokeledger.domain.catalog.wantsPrintedTotal

/** The printed totals the app counts (MainActivity provides them); without them, numbers are shown alone. */
val LocalPrintedTotals = staticCompositionLocalOf<PrintedTotalRepository?> { null }

/**
 * The collector number of [card] as printed: « 133/165 » once the total of its extension is counted, « 133 »
 * meanwhile or when it cannot be (another sub-series, a promo, a personal card, no answer).
 */
@Composable
fun printedCollectorNumber(card: CatalogCard): String? {
    val repository = LocalPrintedTotals.current
    if (repository == null || !card.wantsPrintedTotal()) return card.collectorNumber
    LaunchedEffect(repository, card.setId) { repository.request(card) }
    val totals by repository.totals.collectAsState()
    return card.collectorNumberWith(totals)
}

/**
 * The same for a screen that only gets the extension name and the number (history, collection value): the
 * extension is found by its exact name, and the number stays alone when it cannot be.
 */
@Composable
fun printedNumber(setName: String?, number: String?): String? {
    val repository = LocalPrintedTotals.current
    if (repository == null || setName == null || !wantsPrintedTotal(setName, number)) return number
    LaunchedEffect(repository, setName) { repository.requestByName(setName) }
    val totals by repository.totalsByName.collectAsState()
    return printedNumberWith(setName, number, totals)
}
