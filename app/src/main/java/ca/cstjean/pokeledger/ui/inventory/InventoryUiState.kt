package ca.cstjean.pokeledger.ui.inventory

import ca.cstjean.pokeledger.domain.catalog.CardSet
import ca.cstjean.pokeledger.domain.catalog.SearchInputError
import ca.cstjean.pokeledger.domain.common.RequestFailure
import ca.cstjean.pokeledger.domain.inventory.CollectionSummary
import ca.cstjean.pokeledger.domain.inventory.InventoryFilter
import ca.cstjean.pokeledger.domain.inventory.OwnedCard
import ca.cstjean.pokeledger.domain.inventory.Possession

/**
 * State of a list of the Collection (Inventaire or Doubles tab). Distinct situations (RM-INV-15): invalid
 * text ([inputError], nothing sent), loading ([isLoading]), error ([failure] with no [items]), empty
 * ([items] empty with none of the others). [isRefreshing] reloads while the cards stay on screen.
 * [items] holds the possessions loaded, one per card and finish; the grid shows [cards], one per card.
 * [summary] is only loaded by the Doubles tab; [summaryFailed] says it could not be read.
 */
data class InventoryUiState(
    val filter: InventoryFilter = InventoryFilter(),
    val items: List<Possession> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: RequestFailure? = null,
    val inputError: SearchInputError? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val sets: List<CardSet> = emptyList(),
    val summary: CollectionSummary? = null,
    val summaryFailed: Boolean = false,
    /** Incremented by each new list (criteria changed, « Réessayer »); a pull keeps it. */
    val listId: Int = 0,
    val scroll: GridScroll = GridScroll()
) {
    val cards: List<OwnedCard> get() = OwnedCard.group(items)

    /** Where to show the grid from: the position saved for this very list, or the top. */
    val initialScroll: GridScroll get() = scroll.takeIf { it.listId == listId }
        ?: GridScroll(listId)
}

/** First visible item of the grid of the list [listId], and its offset in pixels. */
data class GridScroll(val listId: Int = 0, val index: Int = 0, val offset: Int = 0)
